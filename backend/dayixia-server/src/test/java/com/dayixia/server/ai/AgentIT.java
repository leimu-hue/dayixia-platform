package com.dayixia.server.ai;

import com.dayixia.server.support.IntegrationTestBase;
import com.dayixia.server.support.LoginSession;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 智能体管理集成测试：真实迁移脚本、生成列与唯一索引、分段编辑、渠道绑定保护与引用保护。
 */
class AgentIT extends IntegrationTestBase {

    private static String createBody(Long modelId, String name, String toolKeys) {
        return """
                {"name":"%s","description":"","icon":"✨","systemPrompt":"You are a test agent.",
                 "modelIds":[%d],"defaultModelId":%d,"skillIds":[],"toolKeys":%s,
                 "welcomeMessage":"","suggestedQuestions":["帮我读取 README"],"sort":0}
                """.formatted(name, modelId, modelId, toolKeys);
    }

    @Test
    void agentLifecycleAndProtection() throws Exception {
        LoginSession admin = login(SEED_ADMIN_ACCOUNT, SEED_ADMIN_PASSWORD);
        Seeded seeded = seedModelChannel();

        mockMvc.perform(get("/api/admin/ai/tools").with(admin.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(7))
                .andExpect(jsonPath("$.data[0].group").value("edit_file"))
                .andExpect(jsonPath("$.data[5].group").value("skill"))
                .andExpect(jsonPath("$.data[5].tools.length()").value(2));

        mockMvc.perform(post("/api/admin/ai/agents")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(seeded.modelId(), "IT Agent", "[\"skill\"]")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40013));

        mockMvc.perform(post("/api/admin/ai/agents")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(seeded.modelId(), "IT Agent", "[\"read_file\"]")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("IT Agent"))
                .andExpect(jsonPath("$.data.status").value(1))
                .andExpect(jsonPath("$.data.bound").value(false))
                .andExpect(jsonPath("$.data.modelCount").value(1))
                .andExpect(jsonPath("$.data.modelId").value(seeded.modelId()))
                .andExpect(jsonPath("$.data.modelChannelName").value("it-agent-channel"))
                .andExpect(jsonPath("$.data.models[0].channelName").value("it-agent-channel"))
                .andExpect(jsonPath("$.data.toolKeys[0]").value("read_file"))
                .andExpect(jsonPath("$.data.suggestedQuestions[0]").value("帮我读取 README"));

        Long agentId = jdbcTemplate.queryForObject(
                "SELECT id FROM ai_agent WHERE name = 'IT Agent' AND is_deleted = 0", Long.class);
        assertThat(agentId).isNotNull();

        mockMvc.perform(post("/api/admin/ai/agents")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(seeded.modelId(), "IT Agent", "[]")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(40907));

        mockMvc.perform(get("/api/admin/ai/agents")
                        .with(admin.authorize())
                        .param("page", "1")
                        .param("size", "10")
                        .param("keyword", "IT Agent"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list[0].bound").value(false))
                .andExpect(jsonPath("$.data.list[0].modelChannelName").value("it-agent-channel"));

        mockMvc.perform(put("/api/admin/ai/agents/" + agentId + "/basic")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"IT Agent 改\",\"description\":\"desc\",\"icon\":\"🔍\",\"sort\":5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("IT Agent 改"))
                .andExpect(jsonPath("$.data.sort").value(5));

        mockMvc.perform(put("/api/admin/ai/agents/" + agentId + "/prompt")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"systemPrompt\":\"You are a test agent.\",\"welcomeMessage\":\"hi\","
                                + "\"suggestedQuestions\":[\"a\",\"b\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.welcomeMessage").value("hi"))
                .andExpect(jsonPath("$.data.suggestedQuestions.length()").value(2));

        mockMvc.perform(put("/api/admin/ai/agents/" + agentId + "/capabilities")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"skillIds\":[],\"toolKeys\":[\"read_file\",\"write_file\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.toolKeys.length()").value(2));

        mockMvc.perform(put("/api/admin/ai/models/" + seeded.modelId() + "/status")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":0}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(42220));

        mockMvc.perform(put("/api/admin/ai/channels/" + seeded.channelId() + "/status")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":0}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(42220));

        Long platformId = jdbcTemplate.queryForObject(
                "SELECT id FROM ai_channel_account WHERE channel_type = 'PLATFORM'", Long.class);
        mockMvc.perform(put("/api/admin/ai/channel-accounts/" + platformId + "/agent-binding")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"agentId\":" + agentId + ",\"bound\":true}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/admin/ai/agents/" + agentId).with(admin.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.bound").value(true));

        mockMvc.perform(put("/api/admin/ai/agents/" + agentId + "/status")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":0}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(42219));

        mockMvc.perform(delete("/api/admin/ai/agents/" + agentId).with(admin.authorize()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(42219));

        mockMvc.perform(put("/api/admin/ai/channel-accounts/" + platformId + "/agent-binding")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bound\":false}"))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/admin/ai/agents/" + agentId).with(admin.authorize()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/admin/ai/agents/" + agentId).with(admin.authorize()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(40406));

        mockMvc.perform(post("/api/admin/ai/agents")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(seeded.modelId(), "IT Agent 改", "[]")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("IT Agent 改"));
    }

    @Test
    void agentCompactionConfigApiFlow() throws Exception {
        LoginSession admin = login(SEED_ADMIN_ACCOUNT, SEED_ADMIN_PASSWORD);
        Seeded seeded = seedModelChannel();
        mockMvc.perform(post("/api/admin/ai/agents")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(seeded.modelId(), "IT Compaction Agent", "[]")))
                .andExpect(status().isOk());
        Long agentId = jdbcTemplate.queryForObject(
                "SELECT id FROM ai_agent WHERE name = 'IT Compaction Agent' AND is_deleted = 0", Long.class);

        mockMvc.perform(get("/api/admin/ai/agents/" + agentId).with(admin.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.compactionConfig.triggerType").value("TOKEN_COUNT"))
                .andExpect(jsonPath("$.data.compactionConfig.triggerValue").value(24000))
                .andExpect(jsonPath("$.data.compactionConfig.compactionMode").value("WINDOW"))
                .andExpect(jsonPath("$.data.compactionConfig.windowSize").value(40))
                .andExpect(jsonPath("$.data.compactionConfig.compactionPrompt").value(""));

        mockMvc.perform(put("/api/admin/ai/agents/" + agentId + "/compaction")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"triggerType":"CONTEXT_PERCENT","triggerValue":80,
                                 "compactionMode":"MODEL_SUMMARY",
                                 "compactionPrompt":"请总结对话"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.compactionConfig.triggerType").value("CONTEXT_PERCENT"))
                .andExpect(jsonPath("$.data.compactionConfig.triggerValue").value(80))
                .andExpect(jsonPath("$.data.compactionConfig.compactionMode").value("MODEL_SUMMARY"))
                .andExpect(jsonPath("$.data.compactionConfig.windowSize").value(40))
                .andExpect(jsonPath("$.data.compactionConfig.compactionPrompt").value("请总结对话"));

        mockMvc.perform(put("/api/admin/ai/agents/" + agentId + "/compaction")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"triggerType":"TOKEN_COUNT","triggerValue":100,
                                 "compactionMode":"MODEL_SUMMARY","windowSize":20,
                                 "compactionPrompt":"   "}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));

        jdbcTemplate.update("UPDATE ai_model SET context_window_tokens = 0 WHERE id = ?", seeded.modelId());
        mockMvc.perform(put("/api/admin/ai/agents/" + agentId + "/compaction")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"triggerType":"CONTEXT_PERCENT","triggerValue":80,
                                 "compactionMode":"WINDOW","windowSize":20,"compactionPrompt":""}
                                """))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(42249));
        mockMvc.perform(put("/api/admin/ai/agents/" + agentId + "/models")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"modelIds\":[" + seeded.modelId() + "],\"defaultModelId\":"
                                + seeded.modelId() + "}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(42249));
    }

    private Seeded seedModelChannel() {
        jdbcTemplate.update("""
                INSERT INTO ai_channel (brand, name, protocol, base_url, api_key_cipher, ext_params, status, sort)
                VALUES ('IT', 'it-agent-channel', 'OPENAI_COMPATIBLE', 'http://127.0.0.1', '', '{}', 1, 0)
                """);
        Long channelId = jdbcTemplate.queryForObject(
                "SELECT id FROM ai_channel WHERE name = 'it-agent-channel'", Long.class);
        jdbcTemplate.update("""
                INSERT INTO ai_model (channel_id, model_key, display_name, input_modalities, output_modalities,
                                      temperature, max_tokens, ext_params, is_default, status, sort)
                VALUES (?, 'it-agent-model', 'IT Agent Model', 'TEXT', 'TEXT', 1.00, 0, '{}', 0, 1, 0)
                """, channelId);
        Long modelId = jdbcTemplate.queryForObject(
                "SELECT id FROM ai_model WHERE channel_id = ? AND model_key = 'it-agent-model'", Long.class,
                channelId);
        return new Seeded(channelId, modelId);
    }

    private record Seeded(Long channelId, Long modelId) {
    }
}
