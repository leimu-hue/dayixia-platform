package com.dayixia.ai.runtime.service;

import com.dayixia.ai.modelconfig.api.enums.ModelProtocol;
import com.dayixia.ai.modelconfig.api.model.ModelCallConfig;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * 按模型运行配置构建 Spring AI ChatModel 与 ChatClient，关闭框架自动重试并按剩余时间取较小超时。
 */
@Slf4j
@Component
public class ChatClientFactory {

    private static final int MAX_RETRIES = 0;
    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(120);

    /**
     * 创建对话客户端。
     *
     * @param config           模型运行配置
     * @param remainingTimeout 本轮剩余超时
     * @return 对话客户端
     */
    public ChatClient create(ModelCallConfig config, Duration remainingTimeout) {
        return create(config, remainingTimeout, List.of());
    }

    /**
     * 创建带默认顾问的对话客户端。
     *
     * @param config           模型运行配置
     * @param remainingTimeout 本轮剩余超时
     * @param advisors         默认顾问列表
     * @return 对话客户端
     */
    public ChatClient create(ModelCallConfig config, Duration remainingTimeout, List<Advisor> advisors) {
        ChatModel chatModel = createChatModel(config, remainingTimeout);
        ChatClient.Builder builder = ChatClient.builder(chatModel);
        if (advisors != null && !advisors.isEmpty()) {
            builder.defaultAdvisors(advisors.toArray(Advisor[]::new));
        }
        return builder.build();
    }

    /**
     * 创建模型对象，供运行时与压缩摘要模型复用。
     *
     * @param config           模型运行配置
     * @param remainingTimeout 本轮剩余超时
     * @return 模型对象
     */
    public ChatModel createChatModel(ModelCallConfig config, Duration remainingTimeout) {
        if (config == null) {
            log.error("Model call config is missing");
            throw new BusinessException(ErrorCode.SYSTEM_BUSY);
        }
        ModelProtocol protocol = config.protocol();
        if (protocol == null) {
            log.error("Model protocol is missing");
            throw new BusinessException(ErrorCode.SYSTEM_BUSY);
        }
        Duration effectiveTimeout = effectiveTimeout(config.defaultTimeout(), remainingTimeout);
        return switch (protocol) {
            case OPENAI_COMPATIBLE -> createOpenAiChatModel(config, effectiveTimeout);
        };
    }

    private ChatModel createOpenAiChatModel(ModelCallConfig config, Duration timeout) {
        OpenAiChatOptions.Builder builder = OpenAiChatOptions.builder()
                .baseUrl(config.baseUrl())
                .apiKey(config.apiKey())
                .model(config.modelKey())
                .maxRetries(MAX_RETRIES)
                .timeout(timeout);
        if (config.temperature() != null) {
            builder.temperature(config.temperature().doubleValue());
        }
        if (config.maxTokens() != null && config.maxTokens() > 0) {
            builder.maxTokens(config.maxTokens());
        }
        Map<String, Object> extParams = config.extParams();
        if (extParams != null && !extParams.isEmpty()) {
            builder.extraBody(extParams);
        }
        return OpenAiChatModel.builder()
                .options(builder.build())
                .build();
    }

    private static Duration effectiveTimeout(Duration configuredDefault, Duration remainingTimeout) {
        Duration fallback = configuredDefault == null || configuredDefault.isZero() || configuredDefault.isNegative()
                ? DEFAULT_TIMEOUT : configuredDefault;
        if (remainingTimeout == null || remainingTimeout.isZero() || remainingTimeout.isNegative()) {
            return fallback;
        }
        return remainingTimeout.compareTo(fallback) < 0 ? remainingTimeout : fallback;
    }
}
