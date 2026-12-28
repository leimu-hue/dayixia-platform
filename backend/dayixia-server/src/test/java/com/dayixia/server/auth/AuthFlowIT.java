package com.dayixia.server.auth;

import com.dayixia.server.support.IntegrationTestBase;
import com.dayixia.server.support.LoginSession;
import com.dayixia.user.api.model.RegisterRequest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 认证主链路：注册待审核、审核后登录、状态拒绝、登出撤销、唯一约束冲突与审计字段落库。
 */
class AuthFlowIT extends IntegrationTestBase {

    private static final String PASSWORD = "Passw0rd!";

    @Test
    void registeredUserIsPendingAndCannotLoginUntilApproved() throws Exception {
        String username = uniqueName("it_auth_");
        registerPending(username, emailOf(username), PASSWORD);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"account\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40107));

        Long userId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_user WHERE username = ?", Long.class, username);
        LoginSession admin = login(SEED_ADMIN_ACCOUNT, SEED_ADMIN_PASSWORD);
        mockMvc.perform(post("/api/admin/users/" + userId + "/approve").with(admin.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        LoginSession session = login(username, PASSWORD);
        mockMvc.perform(get("/api/user/me").with(session.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.username").value(username));
    }

    @Test
    void registerReturnsNoSessionAndNoCookies() throws Exception {
        String username = uniqueName("it_auth_");
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest(username, emailOf(username), PASSWORD))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(cookie().doesNotExist("dx_access"))
                .andExpect(cookie().doesNotExist("dx_refresh"));
    }

    @Test
    void rejectedUserLoginReturnsReasonAndCanBeApprovedLater() throws Exception {
        String username = uniqueName("it_auth_");
        registerPending(username, emailOf(username), PASSWORD);
        Long userId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_user WHERE username = ?", Long.class, username);
        LoginSession admin = login(SEED_ADMIN_ACCOUNT, SEED_ADMIN_PASSWORD);
        mockMvc.perform(post("/api/admin/users/" + userId + "/reject")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"资料不完整\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(post("/api/auth/login")
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "zh-CN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"account\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40108))
                .andExpect(jsonPath("$.msg").value("账号审核未通过：资料不完整"));
    }

    @Test
    void registeredUserRowIsPersistedWithPendingStatusAndAuditFields() throws Exception {
        String username = uniqueName("it_auth_");
        registerPending(username, emailOf(username), PASSWORD);

        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT status, reject_reason, create_time, update_time, create_user_id, update_user_id, is_deleted "
                        + "FROM sys_user WHERE username = ?", username);

        assertThat(((Number) row.get("status")).intValue()).isEqualTo(2);
        assertThat(row.get("reject_reason")).isEqualTo("");
        assertThat(row.get("create_time")).isNotNull();
        assertThat(row.get("update_time")).isNotNull();
        assertThat(((Number) row.get("create_user_id")).longValue()).isZero();
        assertThat(((Number) row.get("update_user_id")).longValue()).isZero();
        assertThat(((Number) row.get("is_deleted")).intValue()).isZero();
    }

    @Test
    void logoutRevokesAccessToken() throws Exception {
        String username = uniqueName("it_auth_");
        LoginSession session = register(username, emailOf(username), PASSWORD);

        mockMvc.perform(post("/api/auth/logout").with(session.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(get("/api/user/me").with(session.authorize()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40105));
    }

    @Test
    void duplicateUsernameReturnsConflict() throws Exception {
        String username = uniqueName("it_auth_");
        registerPending(username, emailOf(username), PASSWORD);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest(username, uniqueName("it_dup_") + "@example.com", PASSWORD))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(40901));
    }
}
