package com.dayixia.server.persistence;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.server.support.IntegrationTestBase;
import com.dayixia.server.support.LoginSession;
import com.dayixia.user.api.enums.Role;
import com.dayixia.user.entity.SysUser;
import com.dayixia.user.mapper.UserMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 持久层行为：分页插件、逻辑删除过滤、审计字段自动填充、唯一索引并发写入。
 *
 * <p>这些行为只由真库 + 真实持久层产生：分页依赖方言与拦截器，软删除依赖逻辑删除条件，
 * 审计字段依赖元数据处理器，唯一性依赖库内索引。
 */
class PersistenceIT extends IntegrationTestBase {

    /**
     * 仅用于直插账号行的占位哈希，不参与任何登录。
     */
    private static final String PLACEHOLDER_HASH = "$2a$10$integrationtestplaceholderhashvaluenotusedanywhere00000000000";

    @Autowired
    private UserMapper userMapper;

    @Test
    void paginationAppliesTotalAndPageSize() throws Exception {
        for (int i = 0; i < 3; i++) {
            insertUser(uniqueName("it_page_"));
        }
        LoginSession admin = login(SEED_ADMIN_ACCOUNT, SEED_ADMIN_PASSWORD);

        mockMvc.perform(get("/api/admin/users")
                        .param("page", "1").param("size", "2")
                        .with(admin.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(4))
                .andExpect(jsonPath("$.data.size").value(2))
                .andExpect(jsonPath("$.data.list.length()").value(2));

        mockMvc.perform(get("/api/admin/users")
                        .param("page", "2").param("size", "2")
                        .with(admin.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list.length()").value(2));
    }

    @Test
    void softDeletedRowIsExcludedFromList() throws Exception {
        String username = uniqueName("it_soft_");
        Long userId = insertUser(username);

        userMapper.deleteById(userId);

        LoginSession admin = login(SEED_ADMIN_ACCOUNT, SEED_ADMIN_PASSWORD);
        mockMvc.perform(get("/api/admin/users").param("keyword", username).with(admin.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.list.length()").value(0));

        Integer deleted = jdbcTemplate.queryForObject(
                "SELECT is_deleted FROM sys_user WHERE id = ?", Integer.class, userId);
        assertThat(deleted).isEqualTo(1);
    }

    @Test
    void auditFieldsAreFilledOnInsertAndUpdate() {
        SysUser user = newUser(uniqueName("it_audit_"));
        userMapper.insert(user);

        assertThat(user.getCreateTime()).isNotNull();
        assertThat(user.getUpdateTime()).isNotNull();
        assertThat(user.getCreateUserId()).isZero();
        assertThat(user.getUpdateUserId()).isZero();

        SysUser patch = new SysUser();
        patch.setId(user.getId());
        patch.setNickname("集成测试改名");
        userMapper.updateById(patch);

        assertThat(patch.getUpdateTime()).isNotNull();
        assertThat(patch.getUpdateUserId()).isZero();
        String persistedNickname = jdbcTemplate.queryForObject(
                "SELECT nickname FROM sys_user WHERE id = ?", String.class, user.getId());
        assertThat(persistedNickname).isEqualTo("集成测试改名");

        SysUser wrapperPatch = new SysUser();
        wrapperPatch.setNickname("条件更新改名");
        userMapper.update(wrapperPatch, Wrappers.<SysUser>lambdaUpdate()
                .eq(SysUser::getId, user.getId()));
        assertThat(wrapperPatch.getUpdateTime()).isNotNull();
        assertThat(wrapperPatch.getUpdateUserId()).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT update_user_id FROM sys_user WHERE id = ?", Long.class, user.getId())).isZero();
    }

    @Test
    void loginUpdatesLastLoginAuditFieldsToAccountOwner() throws Exception {
        String username = uniqueName("it_login_audit_");
        register(username, emailOf(username), "Passw0rd!");
        login(username, "Passw0rd!");
        Long userId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_user WHERE username = ?", Long.class, username);
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT last_login_time, update_time, update_user_id FROM sys_user WHERE id = ?", userId);

        assertThat(row.get("last_login_time")).isNotNull();
        assertThat(row.get("update_time")).isNotNull();
        assertThat(((Number) row.get("update_user_id")).longValue()).isEqualTo(userId);
    }

    @Test
    void concurrentInsertOfSameUsernameSucceedsOnce() throws Exception {
        String username = uniqueName("it_race_");
        int contenders = 2;
        CyclicBarrier barrier = new CyclicBarrier(contenders);
        ExecutorService pool = Executors.newFixedThreadPool(contenders);
        try {
            List<Callable<Boolean>> tasks = new ArrayList<>(contenders);
            for (int i = 0; i < contenders; i++) {
                tasks.add(() -> {
                    barrier.await(5, TimeUnit.SECONDS);
                    return insertIgnoringDuplicate(username);
                });
            }
            List<Future<Boolean>> results = pool.invokeAll(tasks);

            long succeeded = 0;
            for (Future<Boolean> result : results) {
                if (result.get(10, TimeUnit.SECONDS)) {
                    succeeded++;
                }
            }
            assertThat(succeeded).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }

        Integer rows = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_user WHERE username = ?", Integer.class, username);
        assertThat(rows).isEqualTo(1);
    }

    private boolean insertIgnoringDuplicate(String username) {
        try {
            insertUser(username);
            return true;
        } catch (DuplicateKeyException e) {
            return false;
        }
    }

    private Long insertUser(String username) {
        SysUser user = newUser(username);
        userMapper.insert(user);
        return user.getId();
    }

    private SysUser newUser(String username) {
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setEmail(emailOf(username));
        user.setPassword(PLACEHOLDER_HASH);
        user.setNickname("集成测试账号");
        user.setRole(Role.USER);
        user.setStatus(EnabledStatus.ENABLED);
        return user;
    }
}
