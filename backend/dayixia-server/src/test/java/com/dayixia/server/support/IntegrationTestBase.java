package com.dayixia.server.support;

import com.dayixia.user.api.model.LoginRequest;
import com.dayixia.user.api.model.RegisterRequest;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptException;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.mysql.MySQLContainer;
import tools.jackson.databind.ObjectMapper;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.atomic.AtomicInteger;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 集成测试基座：完整应用上下文 + 真实 MySQL 容器 + 统一登录入口与清理约定。
 *
 * <p>容器为静态字段并立即启动，全测试进程只启一次，进程退出由容器回收机制销毁；
 * 数据源由 {@link ServiceConnection} 在上下文启动时替换，迁移脚本随之执行，
 * 因此测试验证的结构就是迁移产物。每个用例结束后清空业务表，避免相互污染。
 * 无容器运行时时启动即失败并给出明确原因，不静默跳过。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class IntegrationTestBase {

    /**
     * 种子管理员账号：由 V2__seed_admin_user.sql 写入，清理脚本保留该行。
     */
    protected static final String SEED_ADMIN_ACCOUNT = "admin01";
    /**
     * 种子管理员口令：与 V2__seed_admin_user.sql 注释、默认哈希一致。
     */
    protected static final String SEED_ADMIN_PASSWORD = "admin123456";
    /**
     * 与生产同大版本的镜像，保证方言与默认值行为一致；固定小版本避免拉取漂移。
     */
    private static final String MYSQL_IMAGE = "mysql:8.4";
    @ServiceConnection
    protected static final MySQLContainer MYSQL = new MySQLContainer(MYSQL_IMAGE)
            .withDatabaseName("dayixia_it")
            .withUsername("dayixia")
            .withPassword("dayixia");
    private static final AtomicInteger SEQUENCE = new AtomicInteger();

    static {
        try {
            MYSQL.start();
        } catch (RuntimeException e) {
            throw new IllegalStateException(
                    "Integration tests need a container runtime (Docker or compatible); image: " + MYSQL_IMAGE, e);
        }
    }

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    private DataSource dataSource;

    /**
     * 生成进程内唯一的用户名 / 邮箱前缀，避免用例间唯一约束冲突。
     *
     * @param prefix 业务前缀
     * @return 前缀 + 递增序号
     */
    protected static String uniqueName(String prefix) {
        return prefix + SEQUENCE.incrementAndGet();
    }

    /**
     * 由唯一用户名推导邮箱。
     *
     * @param username 用户名
     * @return 邮箱地址
     */
    protected static String emailOf(String username) {
        return username + "@example.com";
    }

    /**
     * 每个用例后清空业务表，保留迁移历史表与种子管理员。
     */
    @AfterEach
    void cleanBusinessData() {
        try (Connection connection = dataSource.getConnection()) {
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("sql/cleanup.sql"));
        } catch (SQLException | ScriptException e) {
            throw new IllegalStateException(
                    "Failed to clean integration test data; extend src/test/resources/sql/cleanup.sql "
                            + "when a new table is added", e);
        }
    }

    /**
     * 登录并返回登录态。
     *
     * @param account  用户名或邮箱
     * @param password 明文口令
     * @return 登录态
     * @throws Exception 请求执行失败或响应非 200
     */
    protected LoginSession login(String account, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(account, password))))
                .andExpect(status().isOk())
                .andReturn();
        return LoginSession.of(account, result.getResponse());
    }

    /**
     * 注册并返回登录态（注册成功即自动登录）。
     *
     * @param username 用户名
     * @param email    邮箱
     * @param password 明文口令
     * @return 登录态
     * @throws Exception 请求执行失败或响应非 200
     */
    protected LoginSession register(String username, String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterRequest(username, email, password))))
                .andExpect(status().isOk())
                .andReturn();
        return LoginSession.of(username, result.getResponse());
    }
}
