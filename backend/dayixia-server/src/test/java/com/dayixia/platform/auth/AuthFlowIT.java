package com.dayixia.platform.auth;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import com.dayixia.platform.support.IntegrationTestBase;
import com.dayixia.platform.support.LoginSession;
import com.dayixia.user.api.model.RegisterRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 认证主链路：注册即登录、登出撤销、唯一约束冲突、账号行审计字段落库。
 *
 * <p>验证的是过滤器 → 控制器 → 持久层 → 数据库的完整串联，而非单个类的逻辑。
 */
class AuthFlowIT extends IntegrationTestBase {

    private static final String PASSWORD = "Passw0rd!";

    @Test
    void registeredUserCanAccessProtectedResource() throws Exception {
        String username = uniqueName("it_auth_");
        LoginSession session = register(username, emailOf(username), PASSWORD);

        mockMvc.perform(get("/api/user/me").with(session.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.username").value(username))
                .andExpect(jsonPath("$.data.email").value(emailOf(username)));
    }

    @Test
    void registeredUserRowIsPersistedWithAuditFields() throws Exception {
        String username = uniqueName("it_auth_");
        register(username, emailOf(username), PASSWORD);

        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT create_time, update_time, create_user_id, update_user_id, is_deleted "
                        + "FROM sys_user WHERE username = ?", username);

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
        register(username, emailOf(username), PASSWORD);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest(username, uniqueName("it_dup_") + "@example.com", PASSWORD))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(40901));
    }
}
