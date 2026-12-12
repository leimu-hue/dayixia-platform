package com.dayixia.ai.skill.importer;

import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.config.SkillImportProperties;
import com.dayixia.ai.skill.domain.SkillSourceDownload;
import com.dayixia.ai.skill.domain.SkillSourceLocation;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kohsuke.github.GitHub;
import org.kohsuke.github.GitHubAbuseLimitHandler;
import org.kohsuke.github.GitHubBuilder;
import org.kohsuke.github.GitHubRateLimitHandler;
import org.kohsuke.github.HttpConnector;
import org.springframework.util.unit.DataSize;

import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * GitHub 取源测试：默认分支、zipball 落盘、错误映射与大小上限。
 *
 * <p>用本地 HTTP 服务替代 GitHub：github-api 的连接器可替换，因此不需要真实网络。
 */
class RemoteSkillFetcherTest {

    private static final String REPOSITORY_JSON = """
            {"name":"agent-skills","full_name":"vercel-labs/agent-skills","default_branch":"trunk",
             "owner":{"login":"vercel-labs"}}
            """;
    private static final byte[] PACKAGE_BYTES = "PK\u0003\u0004skill-package".getBytes(UTF_8);

    @TempDir
    private Path tempDir;

    private HttpServer server;
    private RemoteSkillFetcher fetcher;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        fetcher = fetcher(DataSize.ofMegabytes(10));
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    private String endpoint() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private SkillImportProperties properties(DataSize maxPackageSize) {
        return new SkillImportProperties(maxPackageSize, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null);
    }

    /**
     * 定位器按入参回填：ref / scanRoot 来自调用方，缺失时为空串。
     */
    private RemoteSkillFetcher fetcher(DataSize maxPackageSize) throws IOException {
        SkillSourceLocator locator = mock(SkillSourceLocator.class);
        when(locator.locate(anyString(), any(), any())).thenAnswer(invocation -> new SkillSourceLocation(
                SkillSourceType.GITHUB, "https://github.com/vercel-labs/agent-skills", "vercel-labs", "agent-skills",
                text(invocation.getArgument(1)), text(invocation.getArgument(2)), "agent-skills.zip"));
        return new RemoteSkillFetcher(HttpClient.newHttpClient(), properties(maxPackageSize), locator,
                mock(RemoteUrlGuard.class), github());
    }

    private static String text(Object value) {
        return value == null ? "" : value.toString();
    }

    /**
     * 连接器关闭自动重定向，与生产装配一致地逐跳处理；本地服务直接返回 200。
     */
    @SuppressWarnings("deprecation")
    private GitHub github() throws IOException {
        return new GitHubBuilder()
                .withEndpoint(endpoint())
                .withRateLimitHandler(GitHubRateLimitHandler.FAIL)
                .withAbuseLimitHandler(GitHubAbuseLimitHandler.FAIL)
                .withConnector((HttpConnector) url -> (HttpURLConnection) url.openConnection())
                .build();
    }

    private void respond(String path, int status, byte[] body) {
        server.createContext(path, exchange -> write(exchange, status, body));
    }

    private void write(HttpExchange exchange, int status, byte[] body) throws IOException {
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
        if (body.length > 0) {
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        }
        exchange.close();
    }

    private void serveRepository() {
        respond("/repos/vercel-labs/agent-skills", 200, REPOSITORY_JSON.getBytes(StandardCharsets.UTF_8));
    }

    private Path target() {
        return tempDir.resolve("source.bin");
    }

    @Test
    void downloadZipballWithDefaultBranchIfRefEmpty() throws IOException {
        serveRepository();
        respond("/repos/vercel-labs/agent-skills/zipball/trunk", 200, PACKAGE_BYTES);

        SkillSourceDownload download = fetcher.fetchTo("https://github.com/vercel-labs/agent-skills", null,
                "skills/react-best-practices", target());

        assertThat(download.source().sourceRef()).isEqualTo("trunk");
        assertThat(download.bytes()).isEqualTo(PACKAGE_BYTES.length);
        assertThat(download.source().sourceType()).isEqualTo(SkillSourceType.GITHUB);
        assertThat(download.source().sourceUrl()).isEqualTo("https://github.com/vercel-labs/agent-skills");
        assertThat(download.source().scanRoot()).isEqualTo("skills/react-best-practices");
        assertThat(download.fileName()).isEqualTo("agent-skills.zip");
        assertThat(Files.readAllBytes(target())).isEqualTo(PACKAGE_BYTES);
    }

    @Test
    void downloadZipballDirectlyForExplicitRef() {
        serveRepository();
        respond("/repos/vercel-labs/agent-skills/zipball/main", 200, PACKAGE_BYTES);

        SkillSourceDownload download = fetcher.fetchTo("https://github.com/vercel-labs/agent-skills", "main",
                "skills/react-best-practices", target());

        assertThat(download.source().sourceRef()).isEqualTo("main");
        assertThat(download.bytes()).isEqualTo(PACKAGE_BYTES.length);
    }

    @Test
    void treatMissingRepoAsImportFailure() {
        respond("/repos/vercel-labs/agent-skills", 404, new byte[0]);

        assertThatThrownBy(() -> fetcher.fetchTo("https://github.com/vercel-labs/agent-skills", null, "",
                target()))
                .isInstanceOf(BusinessException.class)
                .extracting(exception -> ((BusinessException) exception).getErrorCode())
                .isEqualTo(ErrorCode.SKILL_IMPORT_FAILED);
    }

    @Test
    void abortOnSizeLimitExceeded() throws IOException {
        fetcher = fetcher(DataSize.ofBytes(4));
        serveRepository();
        respond("/repos/vercel-labs/agent-skills/zipball/main", 200, PACKAGE_BYTES);

        assertThatThrownBy(() -> fetcher.fetchTo("https://github.com/vercel-labs/agent-skills", "main", "",
                target()))
                .isInstanceOf(BusinessException.class)
                .extracting(exception -> ((BusinessException) exception).getErrorCode())
                .isEqualTo(ErrorCode.FILE_SIZE_EXCEEDED);
    }
}
