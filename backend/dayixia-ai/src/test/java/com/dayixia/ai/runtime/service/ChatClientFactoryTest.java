package com.dayixia.ai.runtime.service;

import com.dayixia.ai.modelconfig.api.enums.ModelProtocol;
import com.dayixia.ai.modelconfig.api.model.ModelCallConfig;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.http.HttpHeaders;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 对话客户端工厂测试：配置映射、关闭自动重试、超时取小与非法配置（对应测试计划 TC-192 / TC-193 / TC-200）。
 */
class ChatClientFactoryTest {

    private static final String SUCCESS_BODY = """
            {"id":"chatcmpl-1","object":"chat.completion","created":1,"model":"test-model",
             "choices":[{"index":0,"message":{"role":"assistant","content":"pong"},"finish_reason":"stop"}]}
            """;

    private final ChatClientFactory factory = new ChatClientFactory();
    private HttpServer server;

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
    }

    @Test
    void create_wrapsConfiguredOptionsInChatClientRequest() {
        AtomicReference<String> path = new AtomicReference<>();
        AtomicReference<String> authorization = new AtomicReference<>();
        AtomicReference<String> body = new AtomicReference<>();
        String baseUrl = startServer(exchange -> {
            path.set(exchange.getRequestURI().getPath());
            authorization.set(exchange.getRequestHeaders().getFirst(HttpHeaders.AUTHORIZATION));
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            writeResponse(exchange, 200, SUCCESS_BODY);
        });
        ModelCallConfig config = new ModelCallConfig(ModelProtocol.OPENAI_COMPATIBLE, baseUrl,
                "test-model", "sk-test", new BigDecimal("0.3"), 128, Map.of("top_p", 0.9),
                Duration.ofSeconds(5), 262144);

        ChatClient chatClient = factory.create(config, Duration.ofSeconds(5));
        ChatResponse response = chatClient.prompt("hi").call().chatResponse();

        assertThat(response.getResult().getOutput().getText()).isEqualTo("pong");
        assertThat(path.get()).isEqualTo("/v1/chat/completions");
        assertThat(authorization.get()).isEqualTo("Bearer sk-test");
        assertThat(body.get())
                .contains("\"model\":\"test-model\"")
                .contains("\"max_tokens\":128")
                .contains("\"temperature\":0.3")
                .contains("\"top_p\":0.9")
                .contains("\"content\":\"hi\"");
    }

    @Test
    void create_disablesAutomaticRetriesOnServerError() {
        AtomicInteger requestCount = new AtomicInteger();
        String baseUrl = startServer(exchange -> {
            requestCount.incrementAndGet();
            exchange.getRequestBody().readAllBytes();
            writeResponse(exchange, 500, "{\"error\":{\"message\":\"server error\"}}");
        });
        ModelCallConfig config = new ModelCallConfig(ModelProtocol.OPENAI_COMPATIBLE, baseUrl,
                "test-model", "sk-test", null, null, null, Duration.ofSeconds(5), 262144);

        ChatClient chatClient = factory.create(config, Duration.ofSeconds(5));

        assertThatThrownBy(() -> chatClient.prompt("hi").call().chatResponse())
                .isInstanceOf(RuntimeException.class);
        assertThat(requestCount.get()).isEqualTo(1);
    }

    @Test
    void create_usesSmallerRemainingTimeout() {
        String baseUrl = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            try {
                Thread.sleep(1500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            writeResponse(exchange, 200, SUCCESS_BODY);
        });
        ModelCallConfig config = new ModelCallConfig(ModelProtocol.OPENAI_COMPATIBLE, baseUrl,
                "test-model", "sk-test", null, null, null, Duration.ofSeconds(5), 262144);

        ChatClient chatClient = factory.create(config, Duration.ofMillis(200));
        long startNanos = System.nanoTime();

        assertThatThrownBy(() -> chatClient.prompt("hi").call().chatResponse())
                .isInstanceOf(RuntimeException.class);
        long elapsedMillis = (System.nanoTime() - startNanos) / 1_000_000L;
        assertThat(elapsedMillis).isLessThan(1400L);
    }

    @Test
    void create_rejectsMissingConfigOrProtocol() {
        assertThatThrownBy(() -> factory.create(null, Duration.ofSeconds(1)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SYSTEM_BUSY));
        ModelCallConfig missingProtocol = new ModelCallConfig(null, "http://127.0.0.1:1/v1",
                "test-model", "sk-test", null, null, null, Duration.ofSeconds(1), 262144);
        assertThatThrownBy(() -> factory.create(missingProtocol, Duration.ofSeconds(1)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SYSTEM_BUSY));
    }

    private String startServer(ExchangeHandler handler) {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/v1/chat/completions", exchange -> {
                try (exchange) {
                    handler.handle(exchange);
                }
            });
            server.start();
            return "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
        } catch (IOException e) {
            throw new IllegalStateException("Failed to start local stub server", e);
        }
    }

    private void writeResponse(HttpExchange exchange, int status, String body) throws IOException {
        byte[] payload = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add(HttpHeaders.CONTENT_TYPE, "application/json");
        exchange.sendResponseHeaders(status, payload.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(payload);
        }
    }

    @FunctionalInterface
    private interface ExchangeHandler {
        void handle(HttpExchange exchange) throws IOException;
    }
}
