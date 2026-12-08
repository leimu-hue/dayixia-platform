package com.dayixia.platform.admin;

import org.junit.jupiter.api.Test;

import com.dayixia.platform.support.IntegrationTestBase;
import com.dayixia.platform.support.LoginSession;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 路径级鉴权串联：角色越权、匿名拒绝、令牌撤销后的失效口径。
 *
 * <p>角色校验由过滤链按路径统一裁决，用例只验证「请求进去、判定出来」的结果，
 * 覆盖普通角色、管理员、无令牌与已撤销令牌四种身份。
 */
class AdminRbacIT extends IntegrationTestBase {

    private static final String PASSWORD = "Passw0rd!";

    @Test
    void normalUserIsDeniedOnAdminPath() throws Exception {
        String username = uniqueName("it_rbac_");
        LoginSession session = register(username, emailOf(username), PASSWORD);

        mockMvc.perform(get("/api/admin/users").with(session.authorize()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40301));
    }

    @Test
    void adminCanReadAdminPath() throws Exception {
        LoginSession admin = login(SEED_ADMIN_ACCOUNT, SEED_ADMIN_PASSWORD);

        mockMvc.perform(get("/api/admin/users").with(admin.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").isNumber());
    }

    @Test
    void anonymousRequestReturnsNotLoggedIn() throws Exception {
        mockMvc.perform(get("/api/user/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40101));
    }

    @Test
    void revokedTokenReturnsRevokedInsteadOfNotLoggedIn() throws Exception {
        String username = uniqueName("it_rbac_");
        LoginSession session = register(username, emailOf(username), PASSWORD);

        mockMvc.perform(post("/api/auth/logout").with(session.authorize()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/admin/users").with(session.authorize()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40105));
    }
}
