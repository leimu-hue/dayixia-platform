package com.dayixia.server.support;

import com.dayixia.user.api.model.LoginRequest;
import com.dayixia.user.api.model.RegisterRequest;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 集成测试基座：完整应用上下文 + 按方言准备的数据库 + 统一登录入口与清理约定。
 *
 * <p>方言与连接地址由环境变量驱动，与运行期共用同一份 {@code dayixia.db.dialect}：
 * MySQL 分支由条件化容器 Bean 提供连接细节（容器随上下文启动、随上下文关闭）；
 * SQLite 分支跳过容器 Bean，由 {@code spring.datasource.url} 连固定路径文件库，
 * 因此无容器运行时也能执行同一批用例。方言与地址不一致时由启动校验拒绝，不会静默跑错库。
 *
 * <p>不使用 {@code @DynamicPropertySource}：动态属性优先级最高，会覆盖环境变量与测试配置，
 * 与「配置驱动」口径冲突。每个用例结束后清空业务表，避免相互污染。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(IntegrationTestBase.ContainerConfig.class)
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
    private static final AtomicInteger SEQUENCE = new AtomicInteger();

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
     * 注册待审核账号（不登录）。
     *
     * @param username 用户名
     * @param email    邮箱
     * @param password 明文口令
     * @throws Exception 请求执行失败或响应非 200
     */
    protected void registerPending(String username, String email, String password) throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterRequest(username, email, password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    /**
     * 注册并把账号置为正常后登录返回登录态，供不关注审核流程的既有用例使用。
     *
     * @param username 用户名
     * @param email    邮箱
     * @param password 明文口令
     * @return 登录态
     * @throws Exception 请求执行失败或响应非 200
     */
    protected LoginSession register(String username, String email, String password) throws Exception {
        registerPending(username, email, password);
        jdbcTemplate.update("UPDATE sys_user SET status = 1 WHERE username = ?", username);
        return login(username, password);
    }

    /**
     * 集成测试的数据源装配。
     *
     * <p>容器条件必须放在 Bean 定义层：只要带 {@link ServiceConnection} 的 Bean 定义存在，
     * 框架就会生成连接细节并覆盖 {@code spring.datasource.url}；在方法体内判断或返回 null 无法阻止覆盖。
     * SQLite 分支跳过该定义后，数据源回退到配置属性，不触发容器运行时检查。
     */
    @TestConfiguration(proxyBeanMethods = false)
    static class ContainerConfig {

        /**
         * MySQL 分支的真实容器：连接细节由 {@link ServiceConnection} 生成。
         *
         * @return MySQL 容器
         */
        @Bean
        @ServiceConnection
        @ConditionalOnProperty(name = "dayixia.db.dialect", havingValue = "mysql", matchIfMissing = true)
        MySQLContainer mysqlContainer() {
            return new MySQLContainer(MYSQL_IMAGE)
                    .withDatabaseName("dayixia_it")
                    .withUsername("dayixia")
                    .withPassword("dayixia");
        }
    }
}
