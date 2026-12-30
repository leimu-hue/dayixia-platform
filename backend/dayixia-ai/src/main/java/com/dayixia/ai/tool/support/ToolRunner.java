package com.dayixia.ai.tool.support;

import com.dayixia.ai.runtime.service.SessionRuntimeContext;
import com.dayixia.ai.skill.api.model.SkillUseMeta;
import com.dayixia.ai.tool.config.ToolTimeout;
import com.dayixia.ai.workspace.support.Utf8Truncation;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.DefaultToolDefinition;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionException;
import org.springframework.ai.tool.metadata.ToolMetadata;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 工具回调装饰器：参数增强、按工具独立超时限时执行、异常转换、结果截断与技能使用采集。
 */
@Slf4j
public final class ToolRunner {

    private static final ObjectMapper MAPPER = JsonMapper.builder().build();
    private static final ExecutorService EXECUTOR = Executors.newVirtualThreadPerTaskExecutor();
    private static final TypeReference<LinkedHashMap<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private ToolRunner() {
    }

    /**
     * 装饰工具回调。
     *
     * @param toolName       工具名
     * @param delegate       原始框架工具回调
     * @param timeout        该工具独立超时配置
     * @param resultMaxBytes 工具结果 UTF-8 字节上限
     * @return 增强后的工具回调
     */
    public static ToolCallback wrap(String toolName, ToolCallback delegate, ToolTimeout timeout, int resultMaxBytes) {
        if (toolName == null || toolName.isBlank() || delegate == null || timeout == null) {
            throw new IllegalStateException("Tool callback decoration requires tool name, delegate and timeout");
        }
        return new DecoratedToolCallback(toolName, delegate, timeout, resultMaxBytes);
    }

    private static String enhanceSchema(String schema) {
        try {
            JsonNode root = MAPPER.readTree(schema == null || schema.isBlank() ? "{}" : schema);
            ObjectNode object = root instanceof ObjectNode node ? node : MAPPER.createObjectNode();
            ObjectNode properties = object.get("properties") instanceof ObjectNode existing
                    ? existing : MAPPER.createObjectNode();
            ObjectNode timeoutProperty = MAPPER.createObjectNode();
            timeoutProperty.put("type", "integer");
            timeoutProperty.put("description",
                    "Optional timeout in milliseconds, clamped to this tool's allowed range.");
            properties.set("timeout", timeoutProperty);
            object.set("properties", properties);
            if (!object.has("type")) {
                object.put("type", "object");
            }
            return MAPPER.writeValueAsString(object);
        } catch (Exception e) {
            log.warn("Failed to enhance tool input schema", e);
            return schema == null || schema.isBlank() ? "{\"type\":\"object\",\"properties\":{}}" : schema;
        }
    }

    private static final class DecoratedToolCallback implements ToolCallback {

        private final String toolName;
        private final ToolCallback delegate;
        private final ToolTimeout timeout;
        private final int resultMaxBytes;

        private DecoratedToolCallback(String toolName, ToolCallback delegate, ToolTimeout timeout,
                                      int resultMaxBytes) {
            this.toolName = toolName;
            this.delegate = delegate;
            this.timeout = timeout;
            this.resultMaxBytes = resultMaxBytes;
        }

        @Override
        public ToolDefinition getToolDefinition() {
            ToolDefinition definition = delegate.getToolDefinition();
            return DefaultToolDefinition.builder()
                    .name(definition.name())
                    .description(definition.description())
                    .inputSchema(enhanceSchema(definition.inputSchema()))
                    .build();
        }

        @Override
        public ToolMetadata getToolMetadata() {
            return delegate.getToolMetadata();
        }

        @Override
        public String call(String toolInput) {
            return call(toolInput, null);
        }

        @Override
        public String call(String toolInput, ToolContext toolContext) {
            SessionRuntimeContext.Context runtime = SessionRuntimeContext.current().orElse(null);
            String toolCallId = runtime == null ? null : runtime.claimNextToolCallId();
            Map<String, Object> arguments;
            try {
                String raw = toolInput == null || toolInput.isBlank() ? "{}" : toolInput;
                arguments = MAPPER.readValue(raw, MAP_TYPE);
                if (arguments == null) {
                    arguments = new LinkedHashMap<>();
                }
            } catch (JacksonException e) {
                log.warn("Invalid tool input JSON toolName={} sessionId={}", toolName, sessionId(runtime));
                return ToolErrors.of(ErrorCode.PARAM_INVALID);
            }
            Object rawTimeout = arguments.remove("timeout");
            Long requestedMillis = parseTimeout(rawTimeout);
            if (requestedMillis == null && rawTimeout != null) {
                return ToolErrors.of(ErrorCode.PARAM_INVALID);
            }
            Duration effective = timeout.clampMillis(requestedMillis);
            long waitMillis = effective.toMillis();
            if (runtime != null) {
                long remainingNanos = runtime.deadlineNanos() - System.nanoTime();
                if (remainingNanos <= 0L) {
                    return ToolErrors.of(ErrorCode.AGENT_TOOL_TIMEOUT);
                }
                long remainingMillis = remainingNanos / 1_000_000L;
                if (remainingMillis <= 0L) {
                    return ToolErrors.of(ErrorCode.AGENT_TOOL_TIMEOUT);
                }
                waitMillis = Math.min(waitMillis, remainingMillis);
            }
            String delegatedInput;
            try {
                delegatedInput = MAPPER.writeValueAsString(arguments);
            } catch (JacksonException e) {
                log.warn("Failed to serialize tool input toolName={} sessionId={}", toolName, sessionId(runtime));
                return ToolErrors.of(ErrorCode.PARAM_INVALID);
            }
            SkillUseRecorder recorder = new SkillUseRecorder();
            ToolContext delegatedContext = ToolContexts.copyWithRecorder(toolContext, recorder);
            Future<String> future;
            try {
                future = EXECUTOR.submit(() -> delegate.call(delegatedInput, delegatedContext));
            } catch (RuntimeException e) {
                log.error("Failed to submit tool execution toolName={} sessionId={}", toolName, sessionId(runtime), e);
                return ToolErrors.of(ErrorCode.SYSTEM_BUSY);
            }
            String result;
            try {
                result = future.get(waitMillis, TimeUnit.MILLISECONDS);
            } catch (TimeoutException e) {
                future.cancel(true);
                log.warn("Tool execution timed out toolName={} sessionId={} timeoutMs={}",
                        toolName, sessionId(runtime), waitMillis);
                result = ToolErrors.of(ErrorCode.AGENT_TOOL_TIMEOUT);
            } catch (InterruptedException e) {
                future.cancel(true);
                Thread.currentThread().interrupt();
                log.error("Tool execution interrupted toolName={} sessionId={}", toolName, sessionId(runtime), e);
                result = ToolErrors.of(ErrorCode.SYSTEM_BUSY);
            } catch (ExecutionException e) {
                result = mapFailure(e.getCause(), runtime);
            }
            SkillUseMeta skillUse = recorder.drain();
            if (runtime != null && toolCallId != null && skillUse != null) {
                runtime.registerSkillUse(toolCallId, skillUse);
            }
            String text = result == null ? "" : result;
            return Utf8Truncation.truncate(text, resultMaxBytes).content();
        }

        private String mapFailure(Throwable cause, SessionRuntimeContext.Context runtime) {
            Throwable current = cause;
            while (current != null) {
                if (current instanceof BusinessException business) {
                    if (business.getErrorCode() == ErrorCode.SYSTEM_BUSY) {
                        log.error("Tool context failure toolName={} sessionId={}", toolName, sessionId(runtime));
                    } else {
                        log.warn("Tool expected failure toolName={} sessionId={} errorCode={}",
                                toolName, sessionId(runtime), business.getErrorCode());
                    }
                    return ToolErrors.of(business.getErrorCode());
                }
                if (current instanceof IOException) {
                    log.error("Tool workspace operation failed toolName={} sessionId={}",
                            toolName, sessionId(runtime), current);
                    return ToolErrors.of(ErrorCode.AGENT_WORKSPACE_ERROR);
                }
                if (current instanceof ToolExecutionException && current.getCause() != null) {
                    current = current.getCause();
                    continue;
                }
                current = current.getCause();
            }
            log.error("Tool execution failed toolName={} sessionId={}", toolName, sessionId(runtime), cause);
            return ToolErrors.of(ErrorCode.SYSTEM_BUSY);
        }

        private static Long parseTimeout(Object value) {
            if (value == null) {
                return null;
            }
            if (value instanceof Boolean || !(value instanceof Number number)) {
                return null;
            }
            double asDouble = number.doubleValue();
            if (!Double.isFinite(asDouble) || asDouble != Math.rint(asDouble) || asDouble <= 0) {
                return null;
            }
            long millis = number.longValue();
            return millis > 0 ? millis : null;
        }

        private static Long sessionId(SessionRuntimeContext.Context runtime) {
            return runtime == null ? null : runtime.sessionId();
        }
    }
}
