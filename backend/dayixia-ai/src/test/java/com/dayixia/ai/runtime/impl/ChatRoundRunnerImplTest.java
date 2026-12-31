package com.dayixia.ai.runtime.impl;

import com.dayixia.ai.agent.api.model.AgentCompactionConfig;
import com.dayixia.ai.modelconfig.api.ModelCatalog;
import com.dayixia.ai.modelconfig.api.enums.ModelProtocol;
import com.dayixia.ai.modelconfig.api.model.ModelCallConfig;
import com.dayixia.ai.runtime.api.exception.ChatRoundExecutionException;
import com.dayixia.ai.runtime.api.model.ChatRoundRequest;
import com.dayixia.ai.runtime.api.model.ChatRoundResult;
import com.dayixia.ai.runtime.api.model.ModelUsage;
import com.dayixia.ai.runtime.config.ChatProperties;
import com.dayixia.ai.runtime.client.ChatClientFactory;
import com.dayixia.ai.runtime.advisor.CompactionAdvisorBuilder;
import com.dayixia.ai.runtime.prompt.SystemPromptBuilder;
import com.dayixia.ai.tool.ToolRegistry;
import com.dayixia.ai.tool.config.ToolTimeout;
import com.dayixia.ai.tool.sandbox.Sandbox;
import com.dayixia.ai.tool.sandbox.SandboxResolver;
import com.dayixia.ai.tool.support.ToolRunner;
import com.dayixia.ai.workspace.api.SessionSkillCatalog;
import com.dayixia.common.ErrorCode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.compaction.CompactionResult;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.DefaultToolDefinition;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;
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
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 对话运行时协调器测试：真实 framework 顾问链 + 本地模型桩。
 */
@ExtendWith(MockitoExtension.class)
class ChatRoundRunnerImplTest {

    private static final String TOOL_CALL_RESPONSE = """
            {"id":"chatcmpl-1","object":"chat.completion","created":1,"model":"test-model",
             "choices":[{"index":0,"message":{"role":"assistant","content":null,
               "tool_calls":[{"id":"call_1","type":"function",
                 "function":{"name":"fixture_echo","arguments":"{\\"text\\":\\"hi\\"}"}}]},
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
    @Mock
    private ModelCatalog modelCatalog;
    @Mock
    private SandboxResolver sandboxResolver;
    @Mock
    private ToolRegistry toolRegistry;
    @Mock
    private SessionSkillCatalog sessionSkillCatalog;

    private SessionService sessionService;
    private List<SessionEvent> storedEvents;
    private final List<String> requestBodies = Collections.synchronizedList(new ArrayList<>());
    private HttpServer server;
    private ChatRoundRunnerImpl runner;

    @BeforeEach
    void setUp() {
        sessionService = mock(SessionService.class);
        storedEvents = Collections.synchronizedList(new ArrayList<>());
        Session session = Session.builder().id("1").build();
        when(sessionService.findOrCreate(any())).thenReturn(session);
        when(sessionService.getEvents(eq("1"), any(EventFilter.class))).thenAnswer(invocation -> {
            EventFilter filter = invocation.getArgument(1);
            synchronized (storedEvents) {
                return filter.apply(new ArrayList<>(storedEvents));
            }
        });
        doAnswer(invocation -> {
            SessionEvent event = invocation.getArgument(0);
            synchronized (storedEvents) {
                storedEvents.add(event);
            }
            return null;
        }).when(sessionService).appendEvent(any(SessionEvent.class));
        lenient().when(sessionService.compact(any(), any(), any())).thenReturn(CompactionResult.unchanged());
        ChatProperties chatProperties = ChatProperties.defaults();
        runner = new ChatRoundRunnerImpl(modelCatalog, new ChatClientFactory(),
                new SystemPromptBuilder(sessionSkillCatalog),
                new CompactionAdvisorBuilder(sessionService, new ChatClientFactory(), chatProperties),
                sandboxResolver, toolRegistry, chatProperties);
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    private void stubModel(String... bodies) {
        String baseUrl = startServer(bodies);
        ModelCallConfig config = new ModelCallConfig(ModelProtocol.OPENAI_COMPATIBLE, baseUrl,
                "test-model", "sk-test", null, null, null, Duration.ofSeconds(10), 262144);
        when(modelCatalog.findCallConfig(10L)).thenReturn(config);
        when(sandboxResolver.resolve(100L, 20L)).thenReturn(new Sandbox(100L, 20L, tempDir, tempDir.getParent()));
    }

    private void stubTool() {
        ToolCallback callback = new ToolCallback() {
            @Override
            public ToolDefinition getToolDefinition() {
                return DefaultToolDefinition.builder()
                        .name("fixture_echo")
                        .description("echo")
                        .inputSchema("{\"type\":\"object\",\"properties\":{\"text\":{\"type\":\"string\"}}}")
                        .build();
            }

            @Override
            public ToolMetadata getToolMetadata() {
                return ToolMetadata.builder().build();
            }

            @Override
            public String call(String toolInput) {
                return call(toolInput, null);
            }

            @Override
            public String call(String toolInput, org.springframework.ai.chat.model.ToolContext toolContext) {
                return "hello";
            }
        };
        ToolCallback wrapped = ToolRunner.wrap("fixture_echo", callback,
                new ToolTimeout(Duration.ofSeconds(2), Duration.ofMillis(100), Duration.ofSeconds(5)), 16384);
        when(toolRegistry.toolCallbacks(any())).thenReturn(Map.of("fixture_echo", wrapped));
    }

    private ChatRoundRequest request(List<String> toolKeys) {
        return new ChatRoundRequest(1L, 2L, "agent", "system prompt", 10L, "test-model", toolKeys,
                List.of(), 100L, 20L, "示例项目", AgentCompactionConfig.defaultConfig());
    }

    @Test
    void finalAnswerCollectsSingleStepAndUsageAndPersistsOnlyAssistantMessage() {
        stubModel(FINAL_RESPONSE);
        when(toolRegistry.toolCallbacks(any())).thenReturn(Map.of());
        synchronized (storedEvents) {
            storedEvents.add(SessionEvent.builder().id("user-1").sessionId("1")
                    .message(new UserMessage("hi")).build());
        }

        ChatRoundResult result = runner.run(request(List.of()));

        assertThat(result.steps()).hasSize(1);
        assertThat(result.steps().get(0).content()).isEqualTo("final answer");
        assertThat(result.steps().get(0).tokenCount()).isEqualTo(4);
        assertThat(result.usages()).containsExactly(new ModelUsage(1, "CHAT", 10L, "test-model",
                7L, 4L, "REPORTED"));
        assertThat(requestBodies).hasSize(1);
        assertThat(requestBodies.get(0))
                .contains("\"system\"")
                .contains("system prompt")
                .contains("\"role\":\"user\"")
                .contains("\"content\":\"hi\"")
                .contains("当前工作区")
                .contains("示例项目");
        synchronized (storedEvents) {
            assertThat(storedEvents).hasSize(2);
        }
    }

    @Test
    void toolLoopCollectsStepsAndPersistsToolResultThroughSessionService() {
        stubModel(TOOL_CALL_RESPONSE, FINAL_RESPONSE);
        stubTool();
        synchronized (storedEvents) {
            storedEvents.add(SessionEvent.builder().id("user-1").sessionId("1")
                    .message(new UserMessage("hi")).build());
        }

        ChatRoundResult result = runner.run(request(List.of("fixture_echo")));

        assertThat(result.steps()).hasSize(3);
        assertThat(result.steps().get(0).toolCalls()).singleElement()
                .satisfies(call -> assertThat(call.name()).isEqualTo("fixture_echo"));
        assertThat(result.steps().get(1).type().name()).isEqualTo("TOOL_RESULT");
        assertThat(result.steps().get(1).content()).isEqualTo("hello");
        assertThat(result.steps().get(2).content()).isEqualTo("final answer");
        assertThat(result.usages()).extracting(ModelUsage::callNo).containsExactly(1, 2);
        assertThat(result.usages()).extracting(ModelUsage::completionTokens).containsExactly(3L, 4L);
        assertThat(requestBodies).hasSize(2);
        assertThat(requestBodies.get(0)).contains("\"tools\"").contains("\"fixture_echo\"");
        assertThat(requestBodies.get(1))
                .contains("\"role\":\"tool\"")
                .contains("\"tool_call_id\":\"call_1\"")
                .contains("\"content\":\"hello\"");
        synchronized (storedEvents) {
            assertThat(storedEvents).hasSize(4);
        }
    }

    @Test
    void unknownToolFailsChatAsBusinessErrorWithCollectedUsage() {
        String unknownToolResponse = TOOL_CALL_RESPONSE.replace("\"fixture_echo\"", "\"missing_tool\"");
        stubModel(unknownToolResponse);
        stubTool();

        assertThatThrownBy(() -> runner.run(request(List.of("fixture_echo"))))
                .isInstanceOfSatisfying(ChatRoundExecutionException.class, e -> {
                    assertThat(e.businessException().getErrorCode()).isEqualTo(ErrorCode.AI_CHAT_FAILED);
                    assertThat(e.usages()).hasSize(1);
                });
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
