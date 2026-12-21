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
 * 渠道账号管理集成测试：平台种子、账号增删改查、绑定智能体与引用保护。
 *
 * <p>使用真实迁移脚本与数据库；凭证原文不落库、不回显只通过接口断言验证。
 */
class ChannelAccountIT extends IntegrationTestBase {

    @Test
    void channelAccountLifecycleAndBindingProtection() throws Exception {
        LoginSession admin = login(SEED_ADMIN_ACCOUNT, SEED_ADMIN_PASSWORD);

        mockMvc.perform(get("/api/admin/ai/channel-types").with(admin.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].type").value("PLATFORM"))
                .andExpect(jsonPath("$.data[1].type").value("QQ"));

        mockMvc.perform(get("/api/admin/ai/channel-accounts").with(admin.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list[0].accountKey").value("platform-default"));

        mockMvc.perform(post("/api/admin/ai/channel-accounts")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelType":"QQ","accountKey":"it-bot-1","displayName":"IT 机器人",
                                 "credential":{"appId":"app-1","appSecret":"secret-1"},"extParams":{"sandbox":false},"sort":0}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.credentialConfigured").value(true))
                .andExpect(jsonPath("$.data.extParams.sandbox").value(false));

        Long qqId = jdbcTemplate.queryForObject(
                "SELECT id FROM ai_channel_account WHERE channel_type = 'QQ' AND account_key = 'it-bot-1'", Long.class);
        String cipher = jdbcTemplate.queryForObject(
                "SELECT credential_cipher FROM ai_channel_account WHERE id = ?", String.class, qqId);
        assertThat(cipher).isNotBlank().doesNotContain("secret-1");

        mockMvc.perform(post("/api/admin/ai/channel-accounts")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelType":"QQ","accountKey":"it-bot-1",
                                 "credential":{"appId":"app-1","appSecret":"secret-1"}}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(40909));

        Long platformId = jdbcTemplate.queryForObject(
                "SELECT id FROM ai_channel_account WHERE channel_type = 'PLATFORM'", Long.class);
        Long agentId = seedAvailableAgent();

        mockMvc.perform(put("/api/admin/ai/channel-accounts/" + qqId + "/agent-binding")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"agentId\":" + agentId + ",\"bound\":true}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/admin/ai/channel-accounts/" + qqId).with(admin.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.bound").value(true))
                .andExpect(jsonPath("$.data.boundAgentName").value("IT Agent"));

        mockMvc.perform(delete("/api/admin/ai/channel-accounts/" + qqId).with(admin.authorize()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(40400));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ai_channel_account WHERE id = ? AND is_deleted = 0", Integer.class, qqId))
                .isEqualTo(1);

        mockMvc.perform(put("/api/admin/ai/channel-accounts/" + qqId + "/agent-binding")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bound\":false}"))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/admin/ai/channel-accounts/" + qqId)
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"IT 机器人（改）\",\"sort\":10}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.displayName").value("IT 机器人（改）"))
                .andExpect(jsonPath("$.data.sort").value(10))
                .andExpect(jsonPath("$.data.credentialConfigured").value(true));
        String cipherAfterUpdate = jdbcTemplate.queryForObject(
                "SELECT credential_cipher FROM ai_channel_account WHERE id = ?", String.class, qqId);
        assertThat(cipherAfterUpdate).isEqualTo(cipher);

        mockMvc.perform(put("/api/admin/ai/channel-accounts/" + qqId + "/status")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":0}"))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/admin/ai/channel-accounts/" + qqId + "/agent-binding")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"agentId\":" + agentId + ",\"bound\":true}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(42215));

        mockMvc.perform(put("/api/admin/ai/channel-accounts/" + platformId + "/agent-binding")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"agentId\":" + agentId + ",\"bound\":true}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/admin/ai/channel-accounts/" + platformId).with(admin.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.bound").value(true))
                .andExpect(jsonPath("$.data.boundAgentName").value("IT Agent"));

        mockMvc.perform(put("/api/admin/ai/channel-accounts/" + platformId + "/status")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":0}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(42228));

        mockMvc.perform(delete("/api/admin/ai/channel-accounts/" + platformId).with(admin.authorize()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(40400));

        mockMvc.perform(put("/api/admin/ai/channel-accounts/" + platformId + "/agent-binding")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bound\":false}"))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/admin/ai/channel-accounts/" + qqId + "/status")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":1}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/ai/channel-accounts/" + qqId).with(admin.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value(1))
                .andExpect(jsonPath("$.data.accountKey").value("it-bot-1"));
    }

    private Long seedAvailableAgent() {
        jdbcTemplate.update("""
                INSERT INTO ai_channel (brand, name, protocol, base_url, api_key_cipher, ext_params, status, sort)
                VALUES ('IT', 'it-model-channel', 'OPENAI_COMPATIBLE', 'http://127.0.0.1', '', '{}', 1, 0)
                """);
        Long channelId = jdbcTemplate.queryForObject(
                "SELECT id FROM ai_channel WHERE name = 'it-model-channel'", Long.class);
        jdbcTemplate.update("""
                INSERT INTO ai_model (channel_id, model_key, display_name, input_modalities, output_modalities,
                                      temperature, max_tokens, ext_params, is_default, status, sort)
                VALUES (?, 'it-model', 'IT Model', 'TEXT', 'TEXT', 1.00, 0, '{}', 0, 1, 0)
                """, channelId);
        Long modelId = jdbcTemplate.queryForObject(
                "SELECT id FROM ai_model WHERE channel_id = ? AND model_key = 'it-model'", Long.class, channelId);
        jdbcTemplate.update("""
                INSERT INTO ai_agent (name, description, icon, system_prompt, welcome_message, suggested_questions,
                                      status, sort)
                VALUES ('IT Agent', '', '', 'You are a test agent.', '', '[]', 1, 0)
                """);
        Long agentId = jdbcTemplate.queryForObject(
                "SELECT id FROM ai_agent WHERE name = 'IT Agent'", Long.class);
        jdbcTemplate.update("""
                INSERT INTO ai_agent_model (agent_id, model_id, is_default, sort) VALUES (?, ?, 1, 0)
                """, agentId, modelId);
        return agentId;
    }
}
