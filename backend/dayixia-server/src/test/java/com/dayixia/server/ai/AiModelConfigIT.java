package com.dayixia.server.ai;

import com.dayixia.ai.modelconfig.crypto.ApiKeyCipher;
import com.dayixia.server.support.IntegrationTestBase;
import com.dayixia.server.support.LoginSession;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 外部调用与密文回归：通道密钥加密落库、列表脱敏、连通性结果分类。
 *
 * <p>外部厂商接口由本地 HTTP 桩替代，不连接真实服务：桩按用例切换成功、鉴权失败与超时三类响应，
 * 验证分类逻辑在真库 + 真过滤链下的实际表现。
 */
class AiModelConfigIT extends IntegrationTestBase {

    private static final String API_KEY = "sk-it-secret-1234";

    private static final String MODEL_KEY = "it-model";

    private static final String SUCCESS_BODY = """
            {"id":"chatcmpl-it","object":"chat.completion","created":1,"model":"it-model",
             "choices":[{"index":0,"message":{"role":"assistant","content":"pong"},"finish_reason":"stop"}],
             "usage":{"prompt_tokens":1,"completion_tokens":1,"total_tokens":2}}
            """;

    private static final String AUTH_FAILED_BODY = """
            {"error":{"message":"Incorrect API key provided","type":"invalid_request_error",
             "param":null,"code":"invalid_api_key"}}
            """;
    private final AtomicReference<StubReply> reply = new AtomicReference<>(StubReply.of(200, SUCCESS_BODY));
    @Autowired
    private ApiKeyCipher apiKeyCipher;
    private HttpServer stub;

    @BeforeEach
    void startStub() throws IOException {
        stub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        stub.createContext("/v1/chat/completions", exchange -> {
            StubReply current = reply.get();
            current.awaitDelay();
            byte[] body = current.body().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            try (exchange) {
                exchange.sendResponseHeaders(current.status(), body.length);
                exchange.getResponseBody().write(body);
            }
        });
        stub.start();
    }

    @AfterEach
    void stopStub() {
        if (stub != null) {
            stub.stop(0);
        }
    }

    @Test
    void channelApiKeyIsStoredAsCipherTextAndMaskedInList() throws Exception {
        LoginSession admin = login(SEED_ADMIN_ACCOUNT, SEED_ADMIN_PASSWORD);
        long channelId = createChannel(admin, uniqueName("it_ch_"));

        String cipher = jdbcTemplate.queryForObject(
                "SELECT api_key_cipher FROM ai_channel WHERE id = ?", String.class, channelId);

        assertThat(cipher).isNotNull().isNotEqualTo(API_KEY).doesNotContain(API_KEY);
        assertThat(apiKeyCipher.decrypt(cipher)).isEqualTo(API_KEY);

        mockMvc.perform(get("/api/admin/ai/channels").with(admin.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].apiKeyMasked").value("****1234"))
                .andExpect(jsonPath("$.data[0].apiKeyConfigured").value(true))
                .andExpect(jsonPath("$.data[0].apiKeyCipher").doesNotExist());
    }

    @Test
    void connectivityTestReportsSuccess() throws Exception {
        reply.set(StubReply.of(200, SUCCESS_BODY));
        LoginSession admin = login(SEED_ADMIN_ACCOUNT, SEED_ADMIN_PASSWORD);

        mockMvc.perform(post("/api/admin/ai/models/" + createTestableModel(admin) + "/test")
                        .with(admin.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.success").value(true))
                .andExpect(jsonPath("$.data.category").value("SUCCESS"));
    }

    @Test
    void connectivityTestReportsAuthFailure() throws Exception {
        reply.set(StubReply.of(401, AUTH_FAILED_BODY));
        LoginSession admin = login(SEED_ADMIN_ACCOUNT, SEED_ADMIN_PASSWORD);

        mockMvc.perform(post("/api/admin/ai/models/" + createTestableModel(admin) + "/test")
                        .with(admin.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.success").value(false))
                .andExpect(jsonPath("$.data.category").value("AUTH_FAILED"));
    }

    @Test
    void connectivityTestReportsTimeout() throws Exception {
        reply.set(new StubReply(200, SUCCESS_BODY, 3_000L));
        LoginSession admin = login(SEED_ADMIN_ACCOUNT, SEED_ADMIN_PASSWORD);

        mockMvc.perform(post("/api/admin/ai/models/" + createTestableModel(admin) + "/test")
                        .with(admin.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.success").value(false))
                .andExpect(jsonPath("$.data.category").value("TIMEOUT"));
    }

    @Test
    void modelContextWindowTokensDefaultsValidatesAndKeepsOnOmittedEdit() throws Exception {
        LoginSession admin = login(SEED_ADMIN_ACCOUNT, SEED_ADMIN_PASSWORD);
        long channelId = createChannel(admin, uniqueName("it_ctx_"));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("channelId", channelId);
        body.put("modelKey", "ctx-model");
        body.put("displayName", "上下文模型");
        body.put("inputModalities", List.of("TEXT"));
        body.put("outputModalities", List.of("TEXT"));
        MvcResult created = mockMvc.perform(post("/api/admin/ai/models")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.contextWindowTokens").value(262144))
                .andReturn();
        long modelId = dataId(created);

        body.put("contextWindowTokens", 0);
        mockMvc.perform(post("/api/admin/ai/models")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));

        Map<String, Object> update = new LinkedHashMap<>(body);
        update.remove("channelId");
        update.put("contextWindowTokens", 128000);
        mockMvc.perform(put("/api/admin/ai/models/" + modelId)
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.contextWindowTokens").value(128000));

        update.remove("contextWindowTokens");
        mockMvc.perform(put("/api/admin/ai/models/" + modelId)
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.contextWindowTokens").value(128000));

        update.put("contextWindowTokens", 10000001);
        mockMvc.perform(put("/api/admin/ai/models/" + modelId)
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));
    }

    /**
     * 建通道 + 建可测模型：通道指向本地桩，模型只支持文本输出。
     */
    private long createTestableModel(LoginSession admin) throws Exception {
        long channelId = createChannel(admin, uniqueName("it_ch_"));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("channelId", channelId);
        body.put("modelKey", MODEL_KEY);
        body.put("displayName", "集成测试模型");
        body.put("inputModalities", List.of("TEXT"));
        body.put("outputModalities", List.of("TEXT"));
        body.put("temperature", 0.5);
        body.put("maxTokens", 16);
        body.put("sort", 0);

        MvcResult result = mockMvc.perform(post("/api/admin/ai/models")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn();
        return dataId(result);
    }

    private long createChannel(LoginSession admin, String name) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("brand", "IT");
        body.put("name", name);
        body.put("protocol", "OPENAI_COMPATIBLE");
        body.put("baseUrl", stubBaseUrl());
        body.put("apiKey", API_KEY);
        body.put("sort", 0);

        MvcResult result = mockMvc.perform(post("/api/admin/ai/channels")
                        .with(admin.authorize())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn();
        return dataId(result);
    }

    private String stubBaseUrl() {
        return "http://127.0.0.1:" + stub.getAddress().getPort() + "/v1";
    }

    private long dataId(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("id").asLong();
    }

    /**
     * 桩响应：状态码 + 响应体 + 可选的延时（用于制造客户端超时）。
     *
     * @param status      HTTP 状态码
     * @param body        响应体
     * @param delayMillis 写响应前的延时，0 表示立即返回
     */
    private record StubReply(int status, String body, long delayMillis) {

        static StubReply of(int status, String body) {
            return new StubReply(status, body, 0L);
        }

        void awaitDelay() {
            if (delayMillis <= 0) {
                return;
            }
            try {
                Thread.sleep(delayMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
