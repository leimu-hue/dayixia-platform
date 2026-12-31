package com.dayixia.server.workspace;

import com.dayixia.ai.runtime.api.ChatRoundRunner;
import com.dayixia.ai.runtime.api.model.ChatRoundResult;
import com.dayixia.ai.runtime.api.model.ChatStep;
import com.dayixia.ai.runtime.api.model.ModelUsage;
import com.dayixia.ai.tool.sandbox.SandboxResolver;
import com.dayixia.ai.workspace.api.ProjectService;
import com.dayixia.server.support.IntegrationTestBase;
import com.dayixia.server.support.LoginSession;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * 项目、会话、消息、文件与管理端只读接口集成测试（SQLite / MySQL 通用）。
 */
class WorkspaceIT extends IntegrationTestBase {

    @MockitoBean
    private ChatRoundRunner chatRoundRunner;

    @Autowired
    private SandboxResolver sandboxResolver;

    @Autowired
    private ProjectService projectService;

    @Test
    void blankProjectChatFilesAndAdminReadOnlyFlow() throws Exception {
        LoginSession admin = login(SEED_ADMIN_ACCOUNT, SEED_ADMIN_PASSWORD);
        Long modelId = seedModelAndAgent(admin, "ws-agent");
        Long platformId = platformChannelAccountId();
        String username = uniqueName("ws_user_");
        LoginSession user = register(username, emailOf(username), "Passw0rd!");

        // 普通用户可用渠道只有平台渠道
        mockMvc.perform(get("/api/projects/channels").with(user.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(platformId))
                .andExpect(jsonPath("$.data[0].isDefault").value(true));

        // 创建空白项目
        var createResult = mockMvc.perform(post("/api/projects")
                        .with(user.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"示例项目\",\"description\":\"用于整理资料\",\"channelAccountId\":"
                                + platformId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.initSource").value("BLANK"))
                .andExpect(jsonPath("$.data.initStatus").value("READY"))
                .andExpect(jsonPath("$.data.sessionCount").value(1))
                .andExpect(jsonPath("$.data.initErrorCode").value(0))
                .andExpect(jsonPath("$.data.initError").value(""))
                .andReturn();
        JsonNode created = objectMapper.readTree(createResult.getResponse().getContentAsString());
        long projectId = created.at("/data/id").asLong();
        long activeSessionId = created.at("/data/activeSessionId").asLong();
        assertThat(projectId).isPositive();
        assertThat(activeSessionId).isPositive();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT channel_account_id FROM ai_project WHERE id = ?", Long.class, projectId))
                .isEqualTo(platformId);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT channel_account_id FROM ai_session WHERE id = ?", Long.class, activeSessionId))
                .isEqualTo(platformId);

        // 列表与详情
        mockMvc.perform(get("/api/projects").param("page", "1").param("size", "10").param("keyword", "示例")
                        .with(user.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list[0].id").value(projectId));
        mockMvc.perform(get("/api/projects/" + projectId).with(user.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.activeSessionId").value(activeSessionId));

        // 会话列表
        mockMvc.perform(get("/api/projects/" + projectId + "/sessions").with(user.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(activeSessionId))
                .andExpect(jsonPath("$.data[0].title").value("新会话"))
                .andExpect(jsonPath("$.data[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$.data[0].lastMessageAt").value(org.hamcrest.Matchers.nullValue()));

        // 发送消息（运行时测试替身：模拟会话记忆写入模型输出）
        when(chatRoundRunner.run(any())).thenAnswer(invocation -> {
            com.dayixia.ai.runtime.api.model.ChatRoundRequest request = invocation.getArgument(0);
            jdbcTemplate.update("""
                    INSERT INTO ai_message (session_id, message_type, content, status, client_message_id)
                    VALUES (?, 'USER_INPUT', ?, 'SUCCESS', ?)
                    """, request.sessionId(), request.content(), request.clientMessageId());
            Long userMessageId = jdbcTemplate.queryForObject(
                    "SELECT id FROM ai_message WHERE session_id = ? AND client_message_id = ?",
                    Long.class, request.sessionId(), request.clientMessageId());
            jdbcTemplate.update("""
                    UPDATE ai_session SET title = ? WHERE id = ? AND title = '新会话'
                    """, request.content(), request.sessionId());
            jdbcTemplate.update("""
                    INSERT INTO ai_message (session_id, message_type, content, status, token_count,
                                            model_id, model_name, agent_name)
                    VALUES (?, 'MODEL_OUTPUT', '你好，我是助手', 'SUCCESS', 5, ?, 'WS Agent Model', 'ws-agent')
                    """, request.sessionId(), modelId);
            return new ChatRoundResult(
                    userMessageId,
                    List.of(ChatStep.modelOutput("你好，我是助手", List.of(), 5)),
                    List.of(new ModelUsage(1, "CHAT", modelId, "WS Agent Model", 3L, 5L, "REPORTED")));
        });
        mockMvc.perform(post("/api/projects/" + projectId + "/sessions/" + activeSessionId + "/messages")
                        .with(user.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"  你好，帮我看看  \",\"clientMessageId\":\"msg-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.messages.length()").value(2))
                .andExpect(jsonPath("$.data.messages[0].type").value("USER_INPUT"))
                .andExpect(jsonPath("$.data.messages[0].content").value("你好，帮我看看"))
                .andExpect(jsonPath("$.data.messages[1].type").value("MODEL_OUTPUT"))
                .andExpect(jsonPath("$.data.messages[1].content").value("你好，我是助手"))
                .andExpect(jsonPath("$.data.messages[1].tokenCount").value(5))
                .andExpect(jsonPath("$.data.messages[1].modelName").value("WS Agent Model"));

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM ai_model_usage_event", Integer.class))
                .isEqualTo(1);
        Map<String, Object> sessionRow = jdbcTemplate.queryForMap(
                "SELECT title, last_message_at, generating FROM ai_session WHERE id = ?", activeSessionId);
        assertThat(sessionRow.get("title")).isEqualTo("你好，帮我看看");
        assertThat(sessionRow.get("last_message_at")).isNotNull();
        assertThat(((Number) sessionRow.get("generating")).intValue()).isZero();

        // 消息历史
        mockMvc.perform(get("/api/projects/" + projectId + "/sessions/" + activeSessionId + "/messages")
                        .with(user.authorize()).param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list.length()").value(2))
                .andExpect(jsonPath("$.data.hasMore").value(false))
                .andExpect(jsonPath("$.data.list[0].type").value("USER_INPUT"))
                .andExpect(jsonPath("$.data.list[1].type").value("MODEL_OUTPUT"));

        // 幂等重复提交
        mockMvc.perform(post("/api/projects/" + projectId + "/sessions/" + activeSessionId + "/messages")
                        .with(user.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"  你好，帮我看看  \",\"clientMessageId\":\"msg-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.messages.length()").value(2));
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM ai_message", Integer.class))
                .isEqualTo(2);

        // 超出正文上限由请求 DTO 校验拒绝
        mockMvc.perform(post("/api/projects/" + projectId + "/sessions/" + activeSessionId + "/messages")
                        .with(user.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"" + "a".repeat(32_769) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));
        // 明显超大的 JSON 请求在应用过滤器按 Content-Length 拒绝
        mockMvc.perform(post("/api/projects/" + projectId + "/sessions/" + activeSessionId + "/messages")
                        .with(user.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"" + "a".repeat(300_000) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40015));
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM ai_message", Integer.class))
                .isEqualTo(2);

        // 项目文件
        Long userId = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username = ?", Long.class, username);
        Path root = sandboxResolver.resolve(userId, projectId).root();
        Files.createDirectories(root.resolve("docs"));
        Files.writeString(root.resolve("README.md"), "# 示例\n");
        Files.writeString(root.resolve("docs/a.txt"), "hello");
        Files.write(root.resolve("assets.logo.png"), new byte[]{1, 2, 3});
        mockMvc.perform(get("/api/projects/" + projectId + "/files").with(user.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].type").value("DIR"))
                .andExpect(jsonPath("$.data[0].name").value("docs"))
                .andExpect(jsonPath("$.data[1].path").value("README.md"));
        mockMvc.perform(get("/api/projects/" + projectId + "/files/content")
                        .param("path", "README.md").with(user.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.path").value("README.md"))
                .andExpect(jsonPath("$.data.content").value("# 示例\n"));
        mockMvc.perform(get("/api/projects/" + projectId + "/files/content")
                        .param("path", "../secret").with(user.authorize()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));
        mockMvc.perform(get("/api/projects/" + projectId + "/files/raw")
                        .param("path", "assets.logo.png").with(user.authorize()))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(content().bytes(new byte[]{1, 2, 3}));

        // 修改项目
        mockMvc.perform(put("/api/projects/" + projectId)
                        .with(user.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"改名项目\",\"description\":\"新描述\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("改名项目"))
                .andExpect(jsonPath("$.data.description").value("新描述"));

        // 管理端只读
        mockMvc.perform(get("/api/admin/projects").with(user.authorize()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40301));
        mockMvc.perform(get("/api/admin/projects").param("keyword", "改名").with(admin.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list[0].ownerUsername").value(username));
        mockMvc.perform(get("/api/admin/projects/" + projectId).with(admin.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.owner.username").value(username))
                .andExpect(jsonPath("$.data.sessions[0].id").value(activeSessionId))
                .andExpect(jsonPath("$.data.messages").doesNotExist());

        // 删除与幂等、目录清理
        mockMvc.perform(delete("/api/projects/" + projectId).with(user.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
        mockMvc.perform(delete("/api/projects/" + projectId).with(user.authorize()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/projects/" + projectId).with(user.authorize()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(40410));
        assertThat(jdbcTemplate.queryForObject("SELECT is_deleted FROM ai_project WHERE id = ?", Integer.class,
                projectId)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM ai_session WHERE project_id = ? AND is_deleted = 0",
                Integer.class, projectId)).isZero();
        int processed = projectService.purgeDueProjects(20);
        assertThat(processed).isGreaterThanOrEqualTo(1);
        assertThat(Files.exists(root)).isFalse();
        assertThat(jdbcTemplate.queryForObject("SELECT data_purge_status FROM ai_project WHERE id = ?", String.class,
                projectId)).isEqualTo("DONE");
    }

    @Test
    void zipProjectImportsAsynchronouslyAndCleansStaging() throws Exception {
        String username = uniqueName("ws_zip_");
        LoginSession user = register(username, emailOf(username), "Passw0rd!");
        Long platformId = platformChannelAccountId();
        byte[] zip = zipBytes();
        MockMultipartFile file = new MockMultipartFile("file", "demo.zip", "application/zip", zip);

        var createResult = mockMvc.perform(multipart("/api/projects/zip")
                        .file(file)
                        .param("name", "压缩包项目")
                        .param("description", "从压缩包创建")
                        .param("channelAccountId", String.valueOf(platformId))
                        .with(user.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.initSource").value("ZIP"))
                .andExpect(jsonPath("$.data.initStatus").value("IMPORTING"))
                .andReturn();
        long projectId = objectMapper.readTree(createResult.getResponse().getContentAsString())
                .at("/data/id").asLong();

        String status = "IMPORTING";
        for (int i = 0; i < 100 && "IMPORTING".equals(status); i++) {
            Thread.sleep(100);
            status = jdbcTemplate.queryForObject(
                    "SELECT init_status FROM ai_project WHERE id = ?", String.class, projectId);
        }
        assertThat(status).isEqualTo("READY");
        mockMvc.perform(get("/api/projects/" + projectId + "/files").with(user.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].path").value("README.md"));
        Long userId = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username = ?", Long.class, username);
        Path root = sandboxResolver.resolve(userId, projectId).root();
        assertThat(Files.exists(root.resolve("README.md"))).isTrue();
        assertThat(Files.exists(root.resolve("top"))).isFalse();
        assertThat(Files.exists(root.getParent().resolve(projectId + ".import"))).isFalse();

        mockMvc.perform(post("/api/projects/github")
                        .with(user.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"http://github.com/a/b\",\"channelAccountId\":" + platformId + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));
    }

    @Test
    void adminTrialProjectInheritsChannelAndDisabledChannelBlocksNewConversations() throws Exception {
        LoginSession admin = login(SEED_ADMIN_ACCOUNT, SEED_ADMIN_PASSWORD);
        Long platformId = platformChannelAccountId();
        mockMvc.perform(post("/api/admin/ai/channel-accounts")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelType":"QQ","accountKey":"it-trial-bot","displayName":"IT 试聊机器人",
                                 "credential":{"appId":"app-1","appSecret":"secret-1"}}
                                """))
                .andExpect(status().isOk());
        Long qqId = jdbcTemplate.queryForObject(
                "SELECT id FROM ai_channel_account WHERE channel_type = 'QQ' AND account_key = 'it-trial-bot'",
                Long.class);
        String username = uniqueName("ws_trial_");
        LoginSession user = register(username, emailOf(username), "Passw0rd!");

        mockMvc.perform(get("/api/projects/channels").with(admin.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].id").value(platformId))
                .andExpect(jsonPath("$.data[0].isDefault").value(true))
                .andExpect(jsonPath("$.data[1].id").value(qqId))
                .andExpect(jsonPath("$.data[1].isDefault").value(false));

        // 缺少渠道参数、不存在、普通用户越权与停用渠道均拒绝且不写项目
        mockMvc.perform(post("/api/projects")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"缺少渠道\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));
        mockMvc.perform(post("/api/projects")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"渠道不存在\",\"channelAccountId\":999999}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(40409));
        mockMvc.perform(post("/api/projects")
                        .with(user.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"越权渠道\",\"channelAccountId\":" + qqId + "}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(42215));
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM ai_project", Integer.class)).isZero();

        var createResult = mockMvc.perform(post("/api/projects")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"试聊 · IT 试聊机器人\",\"channelAccountId\":" + qqId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sessionCount").value(1))
                .andReturn();
        JsonNode created = objectMapper.readTree(createResult.getResponse().getContentAsString());
        long projectId = created.at("/data/id").asLong();
        long activeSessionId = created.at("/data/activeSessionId").asLong();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT channel_account_id FROM ai_project WHERE id = ?", Long.class, projectId))
                .isEqualTo(qqId);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT channel_account_id FROM ai_session WHERE id = ?", Long.class, activeSessionId))
                .isEqualTo(qqId);
        mockMvc.perform(get("/api/projects").with(admin.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list[0].name").value("试聊 · IT 试聊机器人"));
        mockMvc.perform(get("/api/admin/projects").param("keyword", "试聊").with(admin.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));

        // 首个空会话复用；写入消息后新建会话继承项目渠道
        String sessionResult = mockMvc.perform(post("/api/projects/" + projectId + "/sessions")
                        .with(admin.authorize()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(sessionResult).at("/data/id").asLong()).isEqualTo(activeSessionId);
        jdbcTemplate.update("INSERT INTO ai_message (session_id, message_type, content) VALUES (?, 'USER_INPUT', 'seed')",
                activeSessionId);
        String newSessionResult = mockMvc.perform(post("/api/projects/" + projectId + "/sessions")
                        .with(admin.authorize()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long newSessionId = objectMapper.readTree(newSessionResult).at("/data/id").asLong();
        assertThat(newSessionId).isNotEqualTo(activeSessionId);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT channel_account_id FROM ai_session WHERE id = ?", Long.class, newSessionId))
                .isEqualTo(qqId);

        // 停用渠道后：创建项目、新建会话、删除进行中会话、发送消息均返回渠道不可用；读取与删除项目仍可用
        mockMvc.perform(put("/api/admin/ai/channel-accounts/" + qqId + "/status")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":0}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/projects")
                        .with(admin.authorize())
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "zh-CN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"停用渠道试聊\",\"channelAccountId\":" + qqId + "}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(42215))
                .andExpect(jsonPath("$.msg").value("渠道不可用"));
        mockMvc.perform(post("/api/projects/" + projectId + "/sessions").with(admin.authorize())
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "zh-CN"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(42215))
                .andExpect(jsonPath("$.msg").value("渠道不可用"));
        mockMvc.perform(delete("/api/projects/" + projectId + "/sessions/" + newSessionId)
                        .with(admin.authorize()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(42215));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT is_deleted FROM ai_session WHERE id = ?", Integer.class, newSessionId)).isZero();
        mockMvc.perform(post("/api/projects/" + projectId + "/sessions/" + newSessionId + "/messages")
                        .with(admin.authorize())
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "zh-CN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"hello\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(42215))
                .andExpect(jsonPath("$.msg").value("渠道不可用"));
        mockMvc.perform(get("/api/projects/" + projectId).with(admin.authorize()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/projects/" + projectId + "/sessions").with(admin.authorize()))
                .andExpect(status().isOk());

        // 重新启用后恢复新建会话
        mockMvc.perform(put("/api/admin/ai/channel-accounts/" + qqId + "/status")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":1}"))
                .andExpect(status().isOk());
        String recovered = mockMvc.perform(post("/api/projects/" + projectId + "/sessions")
                        .with(admin.authorize()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long recoveredId = objectMapper.readTree(recovered).at("/data/id").asLong();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT channel_account_id FROM ai_session WHERE id = ?", Long.class, recoveredId))
                .isEqualTo(qqId);
    }

    private Long platformChannelAccountId() {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM ai_channel_account WHERE channel_type = 'PLATFORM' AND account_key = 'platform-default'",
                Long.class);
    }

    private static byte[] zipBytes() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("top/README.md"));
            zip.write("# imported\n".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return out.toByteArray();
    }

    private Long seedModelAndAgent(LoginSession admin, String agentName) throws Exception {
        jdbcTemplate.update("""
                INSERT INTO ai_channel (brand, name, protocol, base_url, api_key_cipher, ext_params, status, sort)
                VALUES ('IT', 'it-ws-channel', 'OPENAI_COMPATIBLE', 'http://127.0.0.1', '', '{}', 1, 0)
                """);
        Long channelId = jdbcTemplate.queryForObject(
                "SELECT id FROM ai_channel WHERE name = 'it-ws-channel'", Long.class);
        jdbcTemplate.update("""
                INSERT INTO ai_model (channel_id, model_key, display_name, input_modalities, output_modalities,
                                      temperature, max_tokens, ext_params, is_default, status, sort)
                VALUES (?, 'it-ws-model', 'WS Agent Model', 'TEXT', 'TEXT', 1.00, 0, '{}', 0, 1, 0)
                """, channelId);
        Long modelId = jdbcTemplate.queryForObject(
                "SELECT id FROM ai_model WHERE channel_id = ? AND model_key = 'it-ws-model'", Long.class,
                channelId);
        mockMvc.perform(post("/api/admin/ai/agents")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s","description":"","icon":"✨","systemPrompt":"You are a test agent.",
                                 "modelIds":[%d],"defaultModelId":%d,"skillIds":[],"toolKeys":[],
                                 "welcomeMessage":"","suggestedQuestions":[],"sort":0}
                                """.formatted(agentName, modelId, modelId)))
                .andExpect(status().isOk());
        Long agentId = jdbcTemplate.queryForObject(
                "SELECT id FROM ai_agent WHERE name = ? AND is_deleted = 0", Long.class, agentName);
        Long platformId = jdbcTemplate.queryForObject(
                "SELECT id FROM ai_channel_account WHERE channel_type = 'PLATFORM'", Long.class);
        mockMvc.perform(put("/api/admin/ai/channel-accounts/" + platformId + "/agent-binding")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"agentId\":" + agentId + ",\"bound\":true}"))
                .andExpect(status().isOk());
        return modelId;
    }
}
