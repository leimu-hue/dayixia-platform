package com.dayixia.ai.skill.importer;

import com.dayixia.ai.skill.config.SkillImportProperties;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kohsuke.github.GitHub;
import org.kohsuke.github.GitHubAbuseLimitHandler;
import org.kohsuke.github.GitHubBuilder;
import org.kohsuke.github.GitHubRateLimitHandler;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.GZIPOutputStream;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * GitHub 连接器测试：重定向逐跳校验与拒绝即失败。
 *
 * <p>连接器是本项目唯一能在建连层面注入允许列表校验的位置，行为回归必须被测试锁住。
 */
class GuardedGitHubConnectorTest {

    private static final String REPOSITORY_JSON = """
            {"name":"agent-skills","full_name":"vercel-labs/agent-skills","default_branch":"main",
             "owner":{"login":"vercel-labs"}}
            """;
    private static final byte[] PACKAGE_BYTES = "PK\u0003\u0004skill-package".getBytes(UTF_8);

    private HttpServer server;
    private RemoteUrlGuard guard;
    private GitHub github;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        guard = mock(RemoteUrlGuard.class);
        github = new GitHubBuilder()
                .withEndpoint(endpoint())
                .withRateLimitHandler(GitHubRateLimitHandler.FAIL)
                .withAbuseLimitHandler(GitHubAbuseLimitHandler.FAIL)
                .withConnector(new GuardedGitHubConnector(properties(), guard))
                .build();
        serveJson("/repos/vercel-labs/agent-skills", REPOSITORY_JSON);
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    private String endpoint() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private SkillImportProperties properties() {
        return new SkillImportProperties(null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null);
    }

    private void serveJson(String path, String json) {
        server.createContext(path, exchange -> write(exchange, 200, json.getBytes(UTF_8)));
    }

    private void write(HttpExchange exchange, int status, byte[] body) throws IOException {
        exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
        if (body.length > 0) {
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        }
        exchange.close();
    }

    @Test
    void verifyRedirectTargetBeforeDownload() throws IOException {
        server.createContext("/repos/vercel-labs/agent-skills/zipball/main", exchange -> {
            exchange.getResponseHeaders().add("Location", endpoint() + "/archive");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        server.createContext("/archive", exchange -> write(exchange, 200, PACKAGE_BYTES));

        byte[] packageBytes = github.getRepository("vercel-labs/agent-skills")
                .readZip(InputStream::readAllBytes, "main");

        assertThat(packageBytes).isEqualTo(PACKAGE_BYTES);
        verify(guard, times(3)).validate(any(URI.class));
        List<URI> validated = mockingDetails(guard).getInvocations().stream()
                .map(invocation -> (URI) invocation.getArgument(0))
                .toList();
        assertThat(validated).last().isEqualTo(URI.create(endpoint() + "/archive"));
    }

    @Test
    void decompressGzipBodyBeforeClientParsing() throws IOException {
        // github-api 无条件发 Accept-Encoding: gzip，GitHub 真实响应带 Content-Encoding: gzip。
        AtomicReference<String> acceptEncoding = new AtomicReference<>();
        server.removeContext("/repos/vercel-labs/agent-skills");
        server.createContext("/repos/vercel-labs/agent-skills", exchange -> {
            acceptEncoding.set(exchange.getRequestHeaders().getFirst("Accept-Encoding"));
            exchange.getResponseHeaders().add("Content-Encoding", "gzip");
            write(exchange, 200, gzip(REPOSITORY_JSON.getBytes(UTF_8)));
        });

        String branch = github.getRepository("vercel-labs/agent-skills").getDefaultBranch();

        assertThat(acceptEncoding.get()).isEqualTo("gzip");
        assertThat(branch).isEqualTo("main");
    }

    private static byte[] gzip(byte[] source) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPOutputStream gzipOut = new GZIPOutputStream(out)) {
            gzipOut.write(source);
        }
        return out.toByteArray();
    }

    @Test
    void skipRequestIfValidationFails() {
        doThrow(new BusinessException(ErrorCode.SKILL_SOURCE_FORBIDDEN, "host")).when(guard).validate(any(URI.class));

        assertThatThrownBy(() -> github.getRepository("vercel-labs/agent-skills"))
                .isInstanceOf(BusinessException.class)
                .extracting(exception -> ((BusinessException) exception).getErrorCode())
                .isEqualTo(ErrorCode.SKILL_SOURCE_FORBIDDEN);
    }
}
