package com.dayixia.ai.modelconfig.impl;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.Locale;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.dayixia.ai.config.AiConnectivityProperties;
import com.dayixia.ai.modelconfig.api.enums.ConnectivityCategory;
import com.dayixia.ai.modelconfig.api.enums.Modality;
import com.dayixia.ai.modelconfig.api.enums.ModelProtocol;
import com.dayixia.ai.modelconfig.api.model.ModelTestResultVO;
import com.dayixia.ai.modelconfig.crypto.ApiKeyCipher;
import com.dayixia.ai.modelconfig.entity.AiChannel;
import com.dayixia.ai.modelconfig.entity.AiModel;
import com.dayixia.common.BusinessException;
import com.dayixia.common.ErrorCode;
import com.openai.errors.OpenAIException;
import com.openai.errors.OpenAIIoException;
import com.openai.errors.OpenAIInvalidDataException;
import com.openai.errors.OpenAIRetryableException;
import com.openai.errors.OpenAIServiceException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 连通性测试器。
 *
 * <p>按库内通道与模型配置临时构建 {@link ChatModel}，发起一次最小对话请求（单条 user 消息、最大输出 1、
 * 温度 0、非流式）；超时来自 {@link AiConnectivityProperties}，不重试。结果只用于即时反馈，
 * 不落库、不改变模型状态。按 {@link ModelProtocol} 分支构建不同厂商的 ChatModel，新增协议只扩展该分支。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ModelConnectivityTester {

    private static final int DETAIL_MAX_LENGTH = 200;
    private static final int BODY_DETAIL_MAX_LENGTH = 160;
    private static final int MAX_TOKENS = 1;
    private static final double TEMPERATURE = 0.0;
    private static final int MAX_RETRIES = 0;
    private static final String MASK = "****";

    private final ApiKeyCipher apiKeyCipher;
    private final AiConnectivityProperties properties;

    /**
     * 执行一次连通性测试。
     *
     * @param model   模型实体
     * @param channel 所属通道实体
     * @return 测试结果（成功标志、分类、耗时、脱敏摘要）
     * @throws BusinessException 模型不支持测试 / 密钥解密失败 / 协议不受支持
     */
    public ModelTestResultVO test(AiModel model, AiChannel channel) {
        if (!Modality.containsText(model.getOutputModalities())) {
            throw new BusinessException(ErrorCode.AI_MODEL_NOT_TESTABLE, model.getId());
        }
        String apiKey;
        try {
            apiKey = apiKeyCipher.decrypt(channel.getApiKeyCipher());
        } catch (IllegalStateException e) {
            log.error("Failed to decrypt api key for connectivity test channelId={} modelId={}",
                    channel.getId(), model.getId(), e);
            throw new BusinessException(ErrorCode.SYSTEM_BUSY, e);
        }
        ChatModel chatModel = createChatModel(channel, model, apiKey);
        long startNanos = System.nanoTime();
        try {
            ChatResponse response = chatModel.call(new Prompt("ping"));
            long latencyMs = elapsedMillis(startNanos);
            if (response == null || response.getResults().isEmpty()) {
                log.warn("Connectivity test failed modelId={} category={} reason=no-choices",
                        model.getId(), ConnectivityCategory.SERVER_ERROR);
                return new ModelTestResultVO(false, ConnectivityCategory.SERVER_ERROR, latencyMs,
                        "HTTP 2xx response has no choices");
            }
            log.info("Connectivity test succeeded modelId={} latencyMs={}", model.getId(), latencyMs);
            return new ModelTestResultVO(true, ConnectivityCategory.SUCCESS, latencyMs, "HTTP 200");
        } catch (OpenAIServiceException e) {
            long latencyMs = elapsedMillis(startNanos);
            return handleServiceException(e, apiKey, latencyMs, model.getId());
        } catch (OpenAIIoException e) {
            long latencyMs = elapsedMillis(startNanos);
            ConnectivityCategory category = classifyTransport(e, latencyMs);
            log.warn("Connectivity test failed modelId={} category={} latencyMs={}",
                    model.getId(), category, latencyMs);
            return new ModelTestResultVO(false, category, latencyMs, summarizeException(e, apiKey));
        } catch (OpenAIInvalidDataException e) {
            long latencyMs = elapsedMillis(startNanos);
            log.warn("Connectivity test failed modelId={} category={} latencyMs={}",
                    model.getId(), ConnectivityCategory.SERVER_ERROR, latencyMs);
            return new ModelTestResultVO(false, ConnectivityCategory.SERVER_ERROR, latencyMs,
                    summarizeException(e, apiKey));
        } catch (OpenAIRetryableException e) {
            long latencyMs = elapsedMillis(startNanos);
            log.warn("Connectivity test failed modelId={} category={} latencyMs={}",
                    model.getId(), ConnectivityCategory.SERVER_ERROR, latencyMs);
            return new ModelTestResultVO(false, ConnectivityCategory.SERVER_ERROR, latencyMs,
                    summarizeException(e, apiKey));
        } catch (OpenAIException e) {
            long latencyMs = elapsedMillis(startNanos);
            log.warn("Connectivity test failed modelId={} category={} latencyMs={} errorType={}",
                    model.getId(), ConnectivityCategory.UNKNOWN, latencyMs, e.getClass().getName(), e);
            return new ModelTestResultVO(false, ConnectivityCategory.UNKNOWN, latencyMs,
                    summarizeException(e, apiKey));
        }
    }

    private ModelTestResultVO handleServiceException(OpenAIServiceException e, String apiKey, long latencyMs,
                                                     Long modelId) {
        int status = e.statusCode();
        String body = bodyOf(e);
        ConnectivityCategory category = classifyStatus(status, body);
        log.warn("Connectivity test failed modelId={} category={} status={} latencyMs={}",
                modelId, category, status, latencyMs);
        return new ModelTestResultVO(false, category, latencyMs,
                buildHttpDetail(status, statusText(status), body, apiKey));
    }

    /**
     * 按协议构建 ChatModel；新增厂商协议时在此扩展分支。
     */
    private ChatModel createChatModel(AiChannel channel, AiModel model, String apiKey) {
        ModelProtocol protocol = protocolOf(channel);
        return switch (protocol) {
            case OPENAI_COMPATIBLE -> OpenAiChatModel.builder()
                    .options(OpenAiChatOptions.builder()
                            .baseUrl(channel.getBaseUrl())
                            .apiKey(apiKey)
                            .model(model.getModelKey())
                            .temperature(TEMPERATURE)
                            .maxTokens(MAX_TOKENS)
                            .maxRetries(MAX_RETRIES)
                            .timeout(properties.timeout())
                            .build())
                    .build();
        };
    }

    private ModelProtocol protocolOf(AiChannel channel) {
        try {
            return ModelProtocol.valueOf(channel.getProtocol());
        } catch (IllegalArgumentException e) {
            log.error("Unsupported AI protocol channelId={} protocol={}",
                    channel.getId(), channel.getProtocol(), e);
            throw new BusinessException(ErrorCode.SYSTEM_BUSY, e);
        }
    }

    private ConnectivityCategory classifyStatus(int status, String body) {
        if (status == 401 || status == 403) {
            return ConnectivityCategory.AUTH_FAILED;
        }
        if (status == 404) {
            return ConnectivityCategory.MODEL_NOT_FOUND;
        }
        if (status == 400 && isModelError(body)) {
            return ConnectivityCategory.MODEL_NOT_FOUND;
        }
        return ConnectivityCategory.SERVER_ERROR;
    }

    private boolean isModelError(String body) {
        String lower = body.toLowerCase(Locale.ROOT);
        if (!lower.contains("model")) {
            return false;
        }
        return lower.contains("not found")
                || lower.contains("not exist")
                || lower.contains("does not exist")
                || lower.contains("invalid")
                || lower.contains("unknown");
    }

    private ConnectivityCategory classifyTransport(OpenAIIoException e, long latencyMs) {
        Throwable root = rootCause(e);
        if (root instanceof SocketTimeoutException || root instanceof HttpTimeoutException
                || root instanceof InterruptedIOException) {
            return ConnectivityCategory.TIMEOUT;
        }
        // OkHttp 在调用超时后会关闭 socket，部分路径只留下 SocketException: Socket closed
        if (root instanceof SocketException && latencyMs >= properties.timeout().toMillis()) {
            return ConnectivityCategory.TIMEOUT;
        }
        if (root instanceof IOException) {
            return ConnectivityCategory.NETWORK;
        }
        return ConnectivityCategory.UNKNOWN;
    }

    private String bodyOf(OpenAIServiceException e) {
        Object body = e.body();
        return body == null ? "" : String.valueOf(body);
    }

    private String statusText(int status) {
        HttpStatus httpStatus = HttpStatus.resolve(status);
        return httpStatus == null ? "" : httpStatus.getReasonPhrase();
    }

    private String buildHttpDetail(int status, String statusText, String body, String apiKey) {
        StringBuilder detail = new StringBuilder("HTTP ").append(status);
        if (statusText != null && !statusText.isBlank()) {
            detail.append(' ').append(statusText);
        }
        if (body != null && !body.isBlank()) {
            // 先脱敏再截断，避免密钥被截断后仍残留片段
            String safeBody = apiKey == null || apiKey.isBlank() ? body : body.replace(apiKey, MASK);
            String compact = safeBody.strip();
            if (compact.length() > BODY_DETAIL_MAX_LENGTH) {
                compact = compact.substring(0, BODY_DETAIL_MAX_LENGTH);
            }
            detail.append(": ").append(compact);
        }
        return sanitize(detail.toString(), apiKey);
    }

    private String summarizeException(OpenAIException e, String apiKey) {
        Throwable root = rootCause(e);
        String message = root.getMessage();
        String summary = root.getClass().getSimpleName()
                + (message == null || message.isBlank() ? "" : ": " + message);
        return sanitize(summary, apiKey);
    }

    private String sanitize(String detail, String apiKey) {
        String safe = detail == null ? "" : detail;
        if (apiKey != null && !apiKey.isBlank()) {
            safe = safe.replace(apiKey, MASK);
        }
        return safe.length() > DETAIL_MAX_LENGTH ? safe.substring(0, DETAIL_MAX_LENGTH) : safe;
    }

    private Throwable rootCause(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        return current;
    }

    private long elapsedMillis(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000L;
    }
}
