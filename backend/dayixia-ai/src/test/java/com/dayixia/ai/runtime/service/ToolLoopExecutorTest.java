package com.dayixia.ai.runtime.service;

import com.dayixia.ai.modelconfig.api.enums.ModelProtocol;
import com.dayixia.ai.modelconfig.api.model.ModelCallConfig;
import com.dayixia.ai.runtime.api.enums.ChatStepType;
import com.dayixia.ai.runtime.api.model.ChatRoundRequest;
import com.dayixia.ai.runtime.api.model.ChatRoundResult;
import com.dayixia.ai.runtime.api.model.ChatStep;
import com.dayixia.ai.runtime.api.model.ModelUsage;
import com.dayixia.ai.runtime.config.ChatProperties;
import com.dayixia.ai.tool.ToolRegistry;
import com.dayixia.ai.tool.fixture.valid.FixtureEchoTool;
import com.dayixia.ai.tool.fixture.valid.FixturePairTool;
import com.dayixia.ai.tool.fixture.valid.FixtureSandboxTool;
import com.dayixia.ai.tool.sandbox.Sandbox;
import com.dayixia.common.i18n.MessageHelper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.http.HttpHeaders;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 运行时工具循环测试：通过 ChatClient 发起请求、手动执行工具并逐次记录步骤与用量。
 */
class ToolLoopExecutorTest {

    private static final String TOOL_CALL_RESPONSE = """
            {"id":"chatcmpl-1","object":"chat.completion","created":1,"model":"test-model",
             "choices":[{"index":0,"message":{"role":"assistant","content":null,
               "tool_calls":[{"id":"call_1","type":"function",
                 "function":{"name":"fixture_echo","arguments":"{\\"text\\":\\"hello\\"}"}}]},
               "finish_reason":"tool_calls"}],
             "usage":{"prompt_tokens":5,"completion_tokens":3,"total_tokens":8}}
            """;
    private static final String FINAL_RESPONSE = """
            {"id":"chatcmpl-2","object":"chat.completion","created":1,"model":"test-model",
             "choices":[{"index":0,"message":{"role":"assistant","content":"final answer"},
               "finish_reason":"stop"}],
             "usage":{"prompt_tokens":7,"completion_tokens":4,"total_tokens":11}}
            """;

    @TempDir
    private Path tempDir;

    private final List<String> requestBodies = Collections.synchronizedList(new ArrayList<>());
    private GenericApplicationContext context;
    private ToolLoopExecutor executor;
    private HttpServer server;

    @BeforeEach
    void setUp() {
        context = new GenericApplicationContext();
        context.registerBean(FixtureEchoTool.class);
        context.registerBean(FixturePairTool.class);
        context.registerBean(FixtureSandboxTool.class);
        context.refresh();
        ToolRegistry registry = new ToolRegistry(context, new MessageHelper(new StaticMessageSource()),
                "com.dayixia.ai.tool.fixture.valid");
        ChatProperties properties = new ChatProperties(Duration.ofSeconds(10), Duration.ofMinutes(1),
                8, null, null, null, null, null);
        executor = new ToolLoopExecutor(registry, properties);
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
        context.close();
    }

    @Test
    void finalAnswer_usesChatClientAndReturnsUsage() {
        String baseUrl = startServer(FINAL_RESPONSE);
        ChatClient chatClient = client(baseUrl);

        ChatRoundResult result = execute(chatClient, List.of(), "hi");

        assertThat(result.steps()).hasSize(1);
        ChatStep step = result.steps().get(0);
        assertThat(step.type()).isEqualTo(ChatStepType.MODEL_OUTPUT);
        assertThat(step.content()).isEqualTo("final answer");
        assertThat(step.tokenCount()).isEqualTo(4);
        assertThat(result.usages()).containsExactly(new ModelUsage(1, "CHAT", 10L, "test-model",
                7L, 4L, "REPORTED"));
        assertThat(requestBodies).hasSize(1);
        assertThat(requestBodies.get(0))
                .contains("\"model\":\"test-model\"")
                .contains("\"content\":\"hi\"");
    }

    @Test
    void toolCalls_areExecutedManuallyAndRecordedAsSteps() {
        String baseUrl = startServer(TOOL_CALL_RESPONSE, FINAL_RESPONSE);
        ChatClient chatClient = client(baseUrl);

        ChatRoundResult result = execute(chatClient, List.of("fixture_echo"), "hi");

        assertThat(result.steps()).hasSize(3);
        ChatStep callStep = result.steps().get(0);
        assertThat(callStep.type()).isEqualTo(ChatStepType.MODEL_OUTPUT);
        assertThat(callStep.toolCalls()).singleElement().satisfies(call -> {
            assertThat(call.id()).isEqualTo("call_1");
            assertThat(call.name()).isEqualTo("fixture_echo");
        });
        ChatStep toolStep = result.steps().get(1);
        assertThat(toolStep.type()).isEqualTo(ChatStepType.TOOL_RESULT);
        assertThat(toolStep.toolCallId()).isEqualTo("call_1");
        assertThat(toolStep.toolName()).isEqualTo("fixture_echo");
        assertThat(toolStep.content()).isEqualTo("hello");
        assertThat(result.steps().get(2).content()).isEqualTo("final answer");
        assertThat(result.usages()).extracting(ModelUsage::callNo).containsExactly(1, 2);
        assertThat(result.usages()).extracting(ModelUsage::completionTokens).containsExactly(3L, 4L);
        assertThat(requestBodies).hasSize(2);
        assertThat(requestBodies.get(0)).contains("\"tools\"").contains("\"fixture_echo\"");
        assertThat(requestBodies.get(1))
                .contains("\"role\":\"tool\"")
                .contains("\"tool_call_id\":\"call_1\"")
                .contains("\"content\":\"hello\"");
    }

    private ChatClient client(String baseUrl) {
        ModelCallConfig config = new ModelCallConfig(ModelProtocol.OPENAI_COMPATIBLE, baseUrl,
                "test-model", "sk-test", null, null, null, Duration.ofSeconds(10));
        return new ChatClientFactory().create(config, Duration.ofSeconds(10));
    }

    private ChatRoundResult execute(ChatClient chatClient, List<String> toolKeys, String content) {
        ChatRoundRequest request = new ChatRoundRequest(1L, 2L, "agent", "system", 10L, "test-model",
                toolKeys, List.of(), 100L, 20L, List.of(), content);
        Sandbox sandbox = new Sandbox(100L, 20L, tempDir, tempDir.getParent());
        long deadlineNanos = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        return executor.execute(request, chatClient, sandbox, List.of(new UserMessage(content)), deadlineNanos);
    }

    private String startServer(String... bodies) {
        AtomicInteger count = new AtomicInteger();
        server = createServer(exchange -> {
            requestBodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            String body = bodies[Math.min(count.getAndIncrement(), bodies.length - 1)];
            writeResponse(exchange, 200, body);
        });
        server.start();
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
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
