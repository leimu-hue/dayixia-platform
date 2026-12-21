package com.dayixia.ai.modelconfig.service;

import com.dayixia.ai.modelconfig.api.enums.ConnectivityCategory;
import com.dayixia.ai.modelconfig.api.enums.ModelProtocol;
import com.dayixia.ai.modelconfig.api.model.ModelTestResultVO;
import com.dayixia.ai.modelconfig.config.AiConnectivityProperties;
import com.dayixia.ai.modelconfig.crypto.ApiKeyCipher;
import com.dayixia.ai.modelconfig.entity.AiChannel;
import com.dayixia.ai.modelconfig.entity.AiModel;
import com.dayixia.ai.support.crypto.SecretCipher;
import com.dayixia.ai.support.crypto.SecretCipherProperties;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.common.exception.BusinessException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 连通性测试器测试：ChatClient 请求构造、成功判定、失败分类、详情截断与脱敏（对应测试计划 2.5）。
 */
class ModelConnectivityTesterTest {

    private static final String SECRET =
            Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));
    private static final String API_KEY = "sk-test-key-1234";
    private static final String SUCCESS_BODY = """
            {"id":"chatcmpl-1","object":"chat.completion","created":1,"model":"test-model",
             "choices":[{"index":0,"message":{"role":"assistant","content":"pong"},"finish_reason":"stop"}]}
            """;

    private final AtomicReference<String> capturedPath = new AtomicReference<>();
    private final AtomicReference<String> capturedAuthorization = new AtomicReference<>();
    private final AtomicReference<String> capturedBody = new AtomicReference<>();
    private final AtomicInteger requestCount = new AtomicInteger();

    private ApiKeyCipher cipher;
    private ModelConnectivityTester tester;
    private HttpServer server;

    @BeforeEach
    void setUp() {
        requestCount.set(0);
        cipher = new ApiKeyCipher(new SecretCipher(new SecretCipherProperties(SECRET)));
        tester = new ModelConnectivityTester(cipher, new AiConnectivityProperties(Duration.ofSeconds(10)));
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
    }

    @Test
    void successResponseWithChoices_returnsSuccess() {
        String baseUrl = startServer(200, SUCCESS_BODY);

        ModelTestResultVO result = tester.test(model("TEXT"), channel(baseUrl));

        assertThat(result.success()).isTrue();
        assertThat(result.category()).isEqualTo(ConnectivityCategory.SUCCESS);
        assertThat(result.latencyMs()).isGreaterThanOrEqualTo(0);
        assertThat(result.detail()).isEqualTo("HTTP 200");
    }

    @Test
    void requestUsesMinimalChatCompletionPayload() {
        String baseUrl = startServer(200, SUCCESS_BODY);

        tester.test(model("TEXT"), channel(baseUrl));

        assertThat(capturedPath.get()).isEqualTo("/v1/chat/completions");
        assertThat(capturedAuthorization.get()).isEqualTo("Bearer " + API_KEY);
        assertThat(capturedBody.get())
                .contains("\"model\":\"test-model\"")
                .contains("\"content\":\"ping\"")
                .contains("\"max_tokens\":1");
    }

    @Test
    void unauthorizedResponse_isAuthFailed() {
        String baseUrl = startServer(401, "{\"error\":{\"message\":\"invalid api key\"}}");

        ModelTestResultVO result = tester.test(model("TEXT"), channel(baseUrl));

        assertThat(result.success()).isFalse();
        assertThat(result.category()).isEqualTo(ConnectivityCategory.AUTH_FAILED);
        assertThat(result.detail()).contains("HTTP 401");
    }

    @Test
    void forbiddenResponse_isAuthFailed() {
        String baseUrl = startServer(403, "{\"error\":{\"message\":\"forbidden\"}}");

        assertThat(tester.test(model("TEXT"), channel(baseUrl)).category())
                .isEqualTo(ConnectivityCategory.AUTH_FAILED);
    }

    @Test
    void notFoundResponse_isModelNotFound() {
        String baseUrl = startServer(404, "{\"error\":{\"message\":\"not found\"}}");

        assertThat(tester.test(model("TEXT"), channel(baseUrl)).category())
                .isEqualTo(ConnectivityCategory.MODEL_NOT_FOUND);
    }

    @Test
    void badRequestWithModelHint_isModelNotFound() {
        String baseUrl = startServer(400,
                "{\"error\":{\"message\":\"model not found\",\"type\":\"invalid_request_error\"}}");

        assertThat(tester.test(model("TEXT"), channel(baseUrl)).category())
                .isEqualTo(ConnectivityCategory.MODEL_NOT_FOUND);
    }

    @Test
    void serverError_isServerError() {
        String baseUrl = startServer(502, "{\"error\":{\"message\":\"bad gateway\"}}");

        ModelTestResultVO result = tester.test(model("TEXT"), channel(baseUrl));

        assertThat(result.success()).isFalse();
        assertThat(result.category()).isEqualTo(ConnectivityCategory.SERVER_ERROR);
        assertThat(requestCount.get()).isEqualTo(1);
    }

    @Test
    void successfulResponseWithoutChoices_isServerError() {
        String baseUrl = startServer(200, "{}");

        assertThat(tester.test(model("TEXT"), channel(baseUrl)).category())
                .isEqualTo(ConnectivityCategory.SERVER_ERROR);
    }

    @Test
    void emptyResponseBody_isServerError() {
        String baseUrl = startServer(204, "");

        ModelTestResultVO result = tester.test(model("TEXT"), channel(baseUrl));

        assertThat(result.success()).isFalse();
        assertThat(result.category()).isEqualTo(ConnectivityCategory.SERVER_ERROR);
    }

    @Test
    void detailIsTruncatedTo200Characters() {
        String baseUrl = startServer(500, "{\"error\":\"" + "x".repeat(500) + "\"}");

        ModelTestResultVO result = tester.test(model("TEXT"), channel(baseUrl));

        assertThat(result.detail())
                .startsWith("HTTP 500")
                .hasSize(192)
                .contains("x".repeat(160))
                .doesNotContain("x".repeat(161));
    }

    @Test
    void detailRedactsApiKeyEchoedByVendor() {
        String baseUrl = startServer(500,
                "{\"error\":{\"message\":\"Authorization: Bearer " + API_KEY + "\"}}");

        ModelTestResultVO result = tester.test(model("TEXT"), channel(baseUrl));

        assertThat(result.detail()).doesNotContain(API_KEY);
        assertThat(result.detail()).contains("****");
    }

    @Test
    void nonTextModel_isRejectedBeforeRequest() {
        assertThatThrownBy(() -> tester.test(model("IMAGE"), channel("http://127.0.0.1:1/v1")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_MODEL_NOT_TESTABLE));
    }

    @Test
    void brokenCipher_throwsSystemBusy() {
        AiChannel channel = channel("http://127.0.0.1:1/v1");
        channel.setApiKeyCipher("broken-cipher");

        assertThatThrownBy(() -> tester.test(model("TEXT"), channel))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SYSTEM_BUSY));
    }

    @Test
    void connectionRefused_isNetworkFailure() throws IOException {
        int port;
        try (ServerSocket socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }

        ModelTestResultVO result = tester.test(model("TEXT"), channel("http://127.0.0.1:" + port + "/v1"));

        assertThat(result.success()).isFalse();
        assertThat(result.category()).isEqualTo(ConnectivityCategory.NETWORK);
    }

    @Test
    void slowResponse_isTimeoutFailure() {
        String baseUrl = startDelayedServer(1000);
        ModelConnectivityTester fastTester = new ModelConnectivityTester(cipher,
                new AiConnectivityProperties(Duration.ofMillis(150)));

        ModelTestResultVO result = fastTester.test(model("TEXT"), channel(baseUrl));

        assertThat(result.success()).isFalse();
        assertThat(result.category()).as(result.detail()).isEqualTo(ConnectivityCategory.TIMEOUT);
    }

    private String startServer(int status, String body) {
        server = createServer(exchange -> {
            capture(exchange);
            writeResponse(exchange, status, body);
        });
        server.start();
        return baseUrl();
    }

    private String startDelayedServer(long delayMillis) {
        server = createServer(exchange -> {
            capture(exchange);
            try {
                Thread.sleep(delayMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            writeResponse(exchange, 200, SUCCESS_BODY);
        });
        server.start();
        return baseUrl();
    }

    private HttpServer createServer(ExchangeHandler handler) {
        try {
            HttpServer created = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            created.createContext("/v1/chat/completions", exchange -> {
                try (exchange) {
                    handler.handle(exchange);
                }
            });
            return created;
        } catch (IOException e) {
            throw new IllegalStateException("Failed to start local stub server", e);
        }
    }

    private void capture(HttpExchange exchange) throws IOException {
        requestCount.incrementAndGet();
        capturedPath.set(exchange.getRequestURI().getPath());
        capturedAuthorization.set(exchange.getRequestHeaders().getFirst(HttpHeaders.AUTHORIZATION));
        capturedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
    }

    private void writeResponse(HttpExchange exchange, int status, String body) throws IOException {
        byte[] payload = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add(HttpHeaders.CONTENT_TYPE, "application/json");
        if (payload.length == 0) {
            exchange.sendResponseHeaders(status, -1);
            return;
        }
        exchange.sendResponseHeaders(status, payload.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(payload);
        }
    }

    private String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
    }

    private AiModel model(String outputModalities) {
        AiModel model = new AiModel();
        model.setId(10L);
        model.setModelKey("test-model");
        model.setInputModalities("TEXT");
        model.setOutputModalities(outputModalities);
        return model;
    }

    private AiChannel channel(String baseUrl) {
        AiChannel channel = new AiChannel();
        channel.setId(1L);
        channel.setProtocol(ModelProtocol.OPENAI_COMPATIBLE);
        channel.setBaseUrl(baseUrl);
        channel.setApiKeyCipher(cipher.encrypt(API_KEY));
        channel.setStatus(EnabledStatus.ENABLED);
        return channel;
    }

    @FunctionalInterface
    private interface ExchangeHandler {
        void handle(HttpExchange exchange) throws IOException;
    }
}
