package com.dayixia.server.governance;

import com.dayixia.ai.skill.staging.mapper.AiSkillImportBatchMapper;
import com.dayixia.ai.workspace.api.SessionService;
import com.dayixia.ai.workspace.mapper.AiProjectMapper;
import com.dayixia.fileresource.mapper.FileResourceMapper;
import com.dayixia.server.support.IntegrationTestBase;
import com.dayixia.user.api.enums.Role;
import com.dayixia.user.entity.SysUser;
import com.dayixia.user.impl.security.token.TokenRevocationService;
import com.dayixia.user.mapper.UserMapper;
import com.dayixia.common.enums.EnabledStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 多实例时间标记治理集成验证：凭证领取、租约接管、旧持有者写回失败与版本递增。
 */
class MultiInstanceGovernanceIT extends IntegrationTestBase {

    @Autowired
    private SessionService sessionService;
    @Autowired
    private AiProjectMapper projectMapper;
    @Autowired
    private AiSkillImportBatchMapper batchMapper;
    @Autowired
    private FileResourceMapper fileResourceMapper;
    @Autowired
    private UserMapper userMapper;
    @Autowired
    private TokenRevocationService tokenRevocationService;
    @Autowired
    private JdbcTemplate jdbc;

    private static String token() {
        return UUID.randomUUID().toString();
    }

    @Test
    void sessionGenerating_usesTokenConditionAndReclaimsExpiredHolder() {
        long projectId = System.nanoTime();
        jdbc.update("INSERT INTO ai_session (project_id, status, generating, generating_token) "
                + "VALUES (?, 'ACTIVE', 0, '')", projectId);
        Long sessionId = jdbc.queryForObject("SELECT id FROM ai_session WHERE project_id = ?", Long.class, projectId);
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        String first = token();
        String second = token();

        assertThat(sessionService.tryAcquireGenerating(sessionId, first, now, Duration.ofMinutes(10))).isTrue();
        assertThat(jdbc.queryForObject("SELECT generating_token FROM ai_session WHERE id = ?", String.class,
                sessionId)).isEqualTo(first);

        sessionService.releaseGenerating(sessionId, second);
        assertThat(jdbc.queryForObject("SELECT generating FROM ai_session WHERE id = ?", Integer.class,
                sessionId)).isEqualTo(1);

        LocalDateTime stale = now.minusMinutes(20);
        jdbc.update("UPDATE ai_session SET generating_since = ? WHERE id = ?", stale, sessionId);
        assertThat(sessionService.tryAcquireGenerating(sessionId, second, now, Duration.ofMinutes(10))).isTrue();
        assertThat(jdbc.queryForObject("SELECT generating_token FROM ai_session WHERE id = ?", String.class,
                sessionId)).isEqualTo(second);

        sessionService.releaseGenerating(sessionId, first);
        assertThat(jdbc.queryForObject("SELECT generating FROM ai_session WHERE id = ?", Integer.class,
                sessionId)).isEqualTo(1);
        sessionService.releaseGenerating(sessionId, second);
        assertThat(jdbc.queryForObject("SELECT generating FROM ai_session WHERE id = ?", Integer.class,
                sessionId)).isZero();
        assertThat(jdbc.queryForObject("SELECT generating_token FROM ai_session WHERE id = ?", String.class,
                sessionId)).isEmpty();
    }

    @Test
    void projectImportAndPurge_claimByLeaseAndWriteBackByToken() {
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        String first = token();
        String second = token();
        String projectName = "gov-import-" + System.nanoTime();
        jdbc.update("INSERT INTO ai_project (workspace_id, name, init_status, init_source, init_claim_token, "
                + "init_claim_expires_at, is_deleted) VALUES (?, ?, 'IMPORTING', 'ZIP', '', ?, 0)",
                999L, projectName, now);
        Long importId = jdbc.queryForObject("SELECT id FROM ai_project WHERE name = ?", Long.class, projectName);

        assertThat(projectMapper.claimImport(importId, first, now.plusMinutes(6), now)).isEqualTo(1);
        assertThat(projectMapper.claimImport(importId, second, now.plusMinutes(6), now)).isZero();
        assertThat(projectMapper.markImportReady(importId, second, now)).isZero();
        jdbc.update("UPDATE ai_project SET init_claim_expires_at = ? WHERE id = ?", now.minusSeconds(1), importId);
        assertThat(projectMapper.claimImport(importId, second, now.plusMinutes(6), now)).isEqualTo(1);
        assertThat(projectMapper.markImportReady(importId, first, now)).isZero();
        assertThat(projectMapper.markImportReady(importId, second, now)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT init_status FROM ai_project WHERE id = ?", String.class,
                importId)).isEqualTo("READY");
        assertThat(jdbc.queryForObject("SELECT init_claim_token FROM ai_project WHERE id = ?", String.class,
                importId)).isEmpty();

        String purgeName = "gov-purge-" + System.nanoTime();
        jdbc.update("INSERT INTO ai_project (workspace_id, name, init_status, data_purge_status, "
                + "data_purge_next_at, data_purge_claim_token, data_purge_claim_expires_at, is_deleted) "
                + "VALUES (?, ?, 'READY', 'PENDING', ?, '', ?, 1)", 999L, purgeName, now, now);
        Long purgeId = jdbc.queryForObject("SELECT id FROM ai_project WHERE name = ?", Long.class, purgeName);
        assertThat(projectMapper.selectDueForPurge(now, 20)).extracting(p -> p.getId()).contains(purgeId);
        assertThat(projectMapper.claimPurge(purgeId, first, now.plusMinutes(10), now)).isEqualTo(1);
        assertThat(projectMapper.selectDueForPurge(now, 20)).extracting(p -> p.getId()).doesNotContain(purgeId);
        assertThat(projectMapper.claimPurge(purgeId, second, now.plusMinutes(10), now)).isZero();
        assertThat(projectMapper.markPurgeDone(purgeId, second, now)).isZero();
        jdbc.update("UPDATE ai_project SET data_purge_claim_expires_at = ? WHERE id = ?", now.minusSeconds(1), purgeId);
        assertThat(projectMapper.claimPurge(purgeId, second, now.plusMinutes(10), now)).isEqualTo(1);
        assertThat(projectMapper.markPurgeDone(purgeId, first, now)).isZero();
        assertThat(projectMapper.markPurgeDone(purgeId, second, now)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT data_purge_status FROM ai_project WHERE id = ?", String.class,
                purgeId)).isEqualTo("DONE");
    }

    @Test
    void fileAndSkillCleanup_claimByLeaseAndWriteBackByToken() {
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        String first = token();
        String second = token();
        String storageKey = "gov/" + System.nanoTime();
        jdbc.update("INSERT INTO file_resource (relative_path, store_type, storage_key, status, next_attempt_at, "
                + "cleanup_claim_token, cleanup_claim_expires_at, is_deleted) "
                + "VALUES ('gov', 'LOCAL', ?, 'PENDING_DELETE', ?, '', ?, 0)", storageKey, now, now);
        Long resourceId = jdbc.queryForObject("SELECT id FROM file_resource WHERE storage_key = ?", Long.class,
                storageKey);
        assertThat(fileResourceMapper.selectDue(now, 20)).extracting(r -> r.getId()).contains(resourceId);
        assertThat(fileResourceMapper.claimCleanup(resourceId, first, now.plusMinutes(10), now)).isEqualTo(1);
        assertThat(fileResourceMapper.selectDue(now, 20)).extracting(r -> r.getId()).doesNotContain(resourceId);
        assertThat(fileResourceMapper.claimCleanup(resourceId, second, now.plusMinutes(10), now)).isZero();
        assertThat(fileResourceMapper.markPurgedByIdAndToken(resourceId, second, now)).isZero();
        jdbc.update("UPDATE file_resource SET cleanup_claim_expires_at = ? WHERE id = ?", now.minusSeconds(1),
                resourceId);
        assertThat(fileResourceMapper.claimCleanup(resourceId, second, now.plusMinutes(10), now)).isEqualTo(1);
        assertThat(fileResourceMapper.markPurgedByIdAndToken(resourceId, first, now)).isZero();
        assertThat(fileResourceMapper.markPurgedByIdAndToken(resourceId, second, now)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT status FROM file_resource WHERE id = ?", String.class,
                resourceId)).isEqualTo("PURGED");

        String batchId = UUID.randomUUID().toString().replace("-", "");
        jdbc.update("INSERT INTO ai_skill_import_batch (batch_id, status, expires_at, active_slot, "
                + "prepare_expires_at, cleanup_claim_token, cleanup_claim_expires_at) "
                + "VALUES (?, 'EXPIRED', ?, ?, ?, '', ?)", batchId, now, "released:" + batchId, now, now);
        assertThat(batchMapper.claimCleanup(batchId, first, now.plusMinutes(10))).isEqualTo(1);
        assertThat(batchMapper.claimCleanup(batchId, second, now.plusMinutes(10))).isZero();
        jdbc.update("UPDATE ai_skill_import_batch SET cleanup_claim_expires_at = ? WHERE batch_id = ?",
                now.minusSeconds(1), batchId);
        assertThat(batchMapper.claimCleanup(batchId, second, now.plusMinutes(10))).isEqualTo(1);
        assertThat(batchMapper.deleteByClaim(batchId, first)).isZero();
        assertThat(batchMapper.releaseCleanupClaim(batchId, first, now)).isZero();
        assertThat(batchMapper.deleteByClaim(batchId, second)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_skill_import_batch WHERE batch_id = ?",
                Integer.class, batchId)).isZero();
    }

    @Test
    void userAuthVersion_incrementsAtomicallyAndDrivesRevocationCheck() {
        String username = uniqueName("gov_auth_");
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setEmail(emailOf(username));
        user.setPassword("hash");
        user.setNickname("");
        user.setAvatarResourceId(0L);
        user.setRole(Role.USER);
        user.setStatus(EnabledStatus.ENABLED);
        user.setAuthVersion(0L);
        user.setDeleted(0);
        userMapper.insert(user);
        Long userId = user.getId();

        assertThat(userMapper.selectAuthVersionById(userId)).isZero();
        tokenRevocationService.revokeUser(userId, 7L);
        tokenRevocationService.revokeUser(userId, 7L);
        assertThat(userMapper.selectAuthVersionById(userId)).isEqualTo(2L);
        assertThat(jdbc.queryForObject("SELECT update_user_id FROM sys_user WHERE id = ?", Long.class, userId))
                .isEqualTo(7L);
        assertThat(tokenRevocationService.isRevoked(userId, token(), 2L)).isFalse();
        assertThat(tokenRevocationService.isRevoked(userId, token(), 0L)).isTrue();
        assertThat(tokenRevocationService.isRevoked(Long.MAX_VALUE, token(), 0L)).isTrue();
    }
}
