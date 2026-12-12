package com.dayixia.ai.skill.config;

import com.dayixia.ai.skill.importer.RemoteUrlGuard;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kohsuke.github.GitHub;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicReference;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * GitHub 客户端装配测试：token 只以 {@code Authorization} 头的形式出现，未配置时匿名访问。
 */
class SkillImportConfigTest {

    private static final String REPOSITORY_JSON = """
            {"name":"agent-skills","full_name":"vercel-labs/agent-skills","default_branch":"main",
             "owner":{"login":"vercel-labs"}}
            """;

    private HttpServer server;
    private AtomicReference<String> authorization;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        authorization = new AtomicReference<>();
        server.createContext("/repos/vercel-labs/agent-skills", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            write(exchange, REPOSITORY_JSON.getBytes(UTF_8));
        });
        server.start();
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    private String endpoint() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private static SkillImportProperties properties(String token) {
        return new SkillImportProperties(null, null, null, null, null, null, null, null, null, null, null, null,
                token, null, null, null, null);
    }

    private void write(HttpExchange exchange, byte[] body) throws IOException {
        exchange.sendResponseHeaders(200, body.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        }
        exchange.close();
    }

    /**
     * endpoint 由测试覆盖成本地服务，其余装配（token、限流策略、连接器）都走生产代码。
     */
    private GitHub github(String token) throws IOException {
        return SkillImportConfig.githubBuilder(properties(token), mock(RemoteUrlGuard.class))
                .withEndpoint(endpoint())
                .build();
    }

    @Test
    void accessViaAuthorizationHeaderAfterTokenConfigured() throws IOException {
        github("ghp_test_token").getRepository("vercel-labs/agent-skills");

        assertThat(authorization.get()).isEqualTo("token ghp_test_token");
    }

    @Test
    void anonymousAccessWhenNoToken() throws IOException {
        github(null).getRepository("vercel-labs/agent-skills");

        assertThat(authorization.get()).isNull();
    }
}
