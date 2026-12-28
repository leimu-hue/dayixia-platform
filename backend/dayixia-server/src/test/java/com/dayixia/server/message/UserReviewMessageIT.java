package com.dayixia.server.message;

import com.dayixia.server.support.IntegrationTestBase;
import com.dayixia.server.support.LoginSession;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 用户审核状态机与平台消息联动集成测试。
 */
class UserReviewMessageIT extends IntegrationTestBase {

    private static final String PASSWORD = "Passw0rd!";

    @Test
    void registrationNotifiesAllNormalAdminsAndApprovalNotifiesUser() throws Exception {
        LoginSession admin1 = login(SEED_ADMIN_ACCOUNT, SEED_ADMIN_PASSWORD);
        String admin2Username = uniqueName("it_admin_");
        jdbcTemplate.update("""
                INSERT INTO sys_user (username, email, password, nickname, role, status, reject_reason, auth_version)
                SELECT ?, ?, password, '', 'admin', 1, '', 0 FROM sys_user WHERE username = ?
                """, admin2Username, emailOf(admin2Username), SEED_ADMIN_ACCOUNT);
        LoginSession admin2 = login(admin2Username, SEED_ADMIN_PASSWORD);
        Long admin1Id = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_user WHERE username = ?", Long.class, SEED_ADMIN_ACCOUNT);
        Long admin2Id = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_user WHERE username = ?", Long.class, admin2Username);

        String username = uniqueName("it_review_");
        registerPending(username, emailOf(username), PASSWORD);
        Long userId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_user WHERE username = ?", Long.class, username);

        assertThat(pendingMessageCount(admin1Id, userId)).isEqualTo(1);
        assertThat(pendingMessageCount(admin2Id, userId)).isEqualTo(1);

        mockMvc.perform(get("/api/messages/unread-count").with(admin1.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(1));
        mockMvc.perform(get("/api/messages/unread-count").with(admin2.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(1));
        mockMvc.perform(get("/api/messages").with(admin1.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list[0].channel").value("PLATFORM"))
                .andExpect(jsonPath("$.data.list[0].bizType").value("USER_REVIEW_PENDING"))
                .andExpect(jsonPath("$.data.list[0].bizId").value(userId))
                .andExpect(jsonPath("$.data.list[0].read").value(false));

        mockMvc.perform(get("/api/admin/users")
                        .param("id", String.valueOf(userId))
                        .param("status", "2")
                        .with(admin1.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list[0].id").value(userId))
                .andExpect(jsonPath("$.data.list[0].status").value(2))
                .andExpect(jsonPath("$.data.list[0].rejectReason").value(""));

        mockMvc.perform(post("/api/admin/users/" + userId + "/approve").with(admin1.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        assertThat(unreadPendingMessageCount(admin1Id, userId)).isZero();
        assertThat(unreadPendingMessageCount(admin2Id, userId)).isZero();
        assertThat(approvedMessageCount(userId)).isEqualTo(1);

        mockMvc.perform(get("/api/messages/unread-count").with(admin1.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(0));

        LoginSession user = login(username, PASSWORD);
        mockMvc.perform(get("/api/messages/unread-count").with(user.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(1));
        mockMvc.perform(get("/api/messages").with(user.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list[0].bizType").value("USER_APPROVED"))
                .andExpect(jsonPath("$.data.list[0].bizId").value(userId))
                .andExpect(jsonPath("$.data.list[0].read").value(false));
        Long messageId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_message WHERE user_id = ? AND biz_type = 'USER_APPROVED'", Long.class, userId);
        mockMvc.perform(post("/api/messages/" + messageId + "/read").with(user.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
        mockMvc.perform(post("/api/messages/" + messageId + "/read").with(user.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
        mockMvc.perform(get("/api/messages/unread-count").with(user.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(0));
    }

    @Test
    void rejectMarksAdminMessagesReadAndRejectedUserSeesReason() throws Exception {
        LoginSession admin = login(SEED_ADMIN_ACCOUNT, SEED_ADMIN_PASSWORD);
        Long adminId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_user WHERE username = ?", Long.class, SEED_ADMIN_ACCOUNT);
        String username = uniqueName("it_reject_");
        registerPending(username, emailOf(username), PASSWORD);
        Long userId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_user WHERE username = ?", Long.class, username);

        mockMvc.perform(post("/api/admin/users/" + userId + "/reject")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"  资料不完整  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT reject_reason FROM sys_user WHERE id = ?", String.class, userId)).isEqualTo("资料不完整");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM sys_user WHERE id = ?", Integer.class, userId)).isEqualTo(3);
        assertThat(unreadPendingMessageCount(adminId, userId)).isZero();
        assertThat(approvedMessageCount(userId)).isZero();

        mockMvc.perform(post("/api/auth/login")
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "zh-CN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"account\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40108))
                .andExpect(jsonPath("$.msg").value("账号审核未通过：资料不完整"));

        mockMvc.perform(post("/api/admin/users/" + userId + "/reject")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"再次驳回\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(42247));
        mockMvc.perform(post("/api/admin/users/" + userId + "/reject")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));

        mockMvc.perform(post("/api/admin/users/" + userId + "/approve").with(admin.authorize()))
                .andExpect(status().isOk());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT reject_reason FROM sys_user WHERE id = ?", String.class, userId)).isEmpty();
        assertThat(approvedMessageCount(userId)).isEqualTo(1);
        login(username, PASSWORD);
    }

    @Test
    void statusOperationsRespectStateMachineAndMessageIsolation() throws Exception {
        LoginSession admin = login(SEED_ADMIN_ACCOUNT, SEED_ADMIN_PASSWORD);
        Long adminId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_user WHERE username = ?", Long.class, SEED_ADMIN_ACCOUNT);
        String username = uniqueName("it_status_");
        LoginSession user = register(username, emailOf(username), PASSWORD);
        Long userId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_user WHERE username = ?", Long.class, username);

        mockMvc.perform(put("/api/admin/users/" + adminId + "/status")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":0}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40302));

        mockMvc.perform(put("/api/admin/users/" + userId + "/status")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":0}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/user/me").with(user.authorize()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40105));
        mockMvc.perform(post("/api/auth/login")
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "zh-CN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"account\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40104));
        mockMvc.perform(put("/api/admin/users/" + userId + "/status")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":1}"))
                .andExpect(status().isOk());
        login(username, PASSWORD);

        String pendingUsername = uniqueName("it_pending_");
        registerPending(pendingUsername, emailOf(pendingUsername), PASSWORD);
        Long pendingId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_user WHERE username = ?", Long.class, pendingUsername);
        mockMvc.perform(put("/api/admin/users/" + pendingId + "/status")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":0}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(42247));
        mockMvc.perform(post("/api/admin/users/999999/approve").with(admin.authorize()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(40401));

        // 单条已读按当前用户隔离：用户 A 标记用户 B 的消息不影响 B 的未读
        String userBName = uniqueName("it_msgb_");
        registerPending(userBName, emailOf(userBName), PASSWORD);
        Long userBId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_user WHERE username = ?", Long.class, userBName);
        mockMvc.perform(post("/api/admin/users/" + userBId + "/approve").with(admin.authorize()))
                .andExpect(status().isOk());
        Long userBMessageId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_message WHERE user_id = ? AND biz_type = 'USER_APPROVED'", Long.class, userBId);
        LoginSession userB = login(userBName, PASSWORD);
        mockMvc.perform(post("/api/messages/" + userBMessageId + "/read").with(admin.authorize()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/messages/unread-count").with(userB.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(1));
        mockMvc.perform(post("/api/messages/read-all").with(userB.authorize()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/messages/unread-count").with(userB.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(0));
    }

    private int pendingMessageCount(Long userId, Long bizId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM sys_message
                WHERE user_id = ? AND channel = 'PLATFORM' AND biz_type = 'USER_REVIEW_PENDING' AND biz_id = ?
                """, Integer.class, userId, bizId);
        return count == null ? 0 : count;
    }

    private int unreadPendingMessageCount(Long userId, Long bizId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM sys_message
                WHERE user_id = ? AND channel = 'PLATFORM' AND biz_type = 'USER_REVIEW_PENDING' AND biz_id = ?
                  AND read_time = '1970-01-01 00:00:00'
                """, Integer.class, userId, bizId);
        return count == null ? 0 : count;
    }

    private int approvedMessageCount(Long userId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM sys_message
                WHERE user_id = ? AND channel = 'PLATFORM' AND biz_type = 'USER_APPROVED' AND biz_id = ?
                """, Integer.class, userId, userId);
        return count == null ? 0 : count;
    }
}
