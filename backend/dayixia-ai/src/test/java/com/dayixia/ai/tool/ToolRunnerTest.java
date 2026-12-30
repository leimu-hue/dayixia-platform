package com.dayixia.ai.tool;

import com.dayixia.ai.agent.api.model.AgentCompactionConfig;
import com.dayixia.ai.runtime.service.RuntimeStepCollector;
import com.dayixia.ai.runtime.service.SessionRuntimeContext;
import com.dayixia.ai.skill.api.model.SkillUseMeta;
import com.dayixia.ai.tool.config.ToolTimeout;
import com.dayixia.ai.tool.support.ToolContexts;
import com.dayixia.ai.tool.support.ToolErrors;
import com.dayixia.ai.tool.support.ToolRunner;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.DefaultToolDefinition;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 工具执行装饰器测试：参数增强、独立超时、错误转换、结果截断与技能记录。
 */
class ToolRunnerTest {

    private static final ToolTimeout TIMEOUT = new ToolTimeout(
            Duration.ofMillis(250), Duration.ofMillis(100), Duration.ofMillis(300));

    private static ToolCallback callback(String result) {
        return callback(input -> result);
    }

    private static ToolCallback callback(InputHandler handler) {
        return new ToolCallback() {
            @Override
            public ToolDefinition getToolDefinition() {
                return DefaultToolDefinition.builder()
                        .name("demo_tool")
                        .description("Demo tool")
                        .inputSchema("{\"type\":\"object\",\"properties\":{\"text\":{\"type\":\"string\"}},\"required\":[\"text\"]}")
                        .build();
            }

            @Override
            public ToolMetadata getToolMetadata() {
                return ToolMetadata.builder().build();
            }

            @Override
            public String call(String toolInput) {
                return handler.handle(toolInput);
            }

            @Override
            public String call(String toolInput, ToolContext toolContext) {
                return handler.handle(toolInput);
            }
        };
    }

    @FunctionalInterface
    private interface InputHandler {
        String handle(String input);
    }

    @Test
    void schemaAddsOptionalTimeoutWithoutRemovingRequiredFields() {
        ToolCallback wrapped = ToolRunner.wrap("demo_tool", callback("ok"), TIMEOUT, 16384);

        assertThat(wrapped.getToolDefinition().inputSchema())
                .contains("\"timeout\"")
                .contains("\"type\":\"integer\"")
                .contains("\"required\":[\"text\"]");
    }

    @Test
    void timeoutParameterIsRemovedAndClamped() {
        AtomicReference<String> received = new AtomicReference<>();
        ToolCallback wrapped = ToolRunner.wrap("demo_tool", callback(input -> {
            received.set(input);
            return "ok";
        }), TIMEOUT, 16384);

        String result = wrapped.call("{\"text\":\"hi\",\"timeout\":5000}", ToolContexts.of(null, List.of()));

        assertThat(result).isEqualTo("ok");
        assertThat(received.get()).doesNotContain("timeout").contains("\"text\":\"hi\"");
    }

    @Test
    void timeoutAboveMaximumClampsAndReturnsTimeoutError() {
        ToolCallback wrapped = ToolRunner.wrap("demo_tool", callback(input -> {
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return "late";
        }), TIMEOUT, 16384);
        long start = System.nanoTime();

        String result = wrapped.call("{\"text\":\"hi\",\"timeout\":5000}", ToolContexts.of(null, List.of()));

        long elapsedMillis = (System.nanoTime() - start) / 1_000_000L;
        assertThat(result).isEqualTo(ToolErrors.of(ErrorCode.AGENT_TOOL_TIMEOUT));
        assertThat(elapsedMillis).isLessThan(900L);
    }

    @Test
    void invalidTimeoutTypeReturnsParameterError() {
        ToolCallback wrapped = ToolRunner.wrap("demo_tool", callback("ok"), TIMEOUT, 16384);

        assertThat(wrapped.call("{\"timeout\":\"100\"}", ToolContexts.of(null, List.of())))
                .isEqualTo(ToolErrors.of(ErrorCode.PARAM_INVALID));
        assertThat(wrapped.call("{\"timeout\":true}", ToolContexts.of(null, List.of())))
                .isEqualTo(ToolErrors.of(ErrorCode.PARAM_INVALID));
        assertThat(wrapped.call("{\"timeout\":0}", ToolContexts.of(null, List.of())))
                .isEqualTo(ToolErrors.of(ErrorCode.PARAM_INVALID));
    }

    @Test
    void deadlineRemainingCapsWaitAndReturnsTimeout() {
        ToolCallback wrapped = ToolRunner.wrap("demo_tool", callback(input -> {
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return "late";
        }), TIMEOUT, 16384);
        SessionRuntimeContext.Context context = new SessionRuntimeContext.Context(
                1L, 2L, 3L, "agent", 4L, "model", List.of(), System.nanoTime() + Duration.ofMillis(50).toNanos(),
                new RuntimeStepCollector(), AgentCompactionConfig.defaultConfig());
        long start = System.nanoTime();
        String result;
        try (SessionRuntimeContext.Scope ignored = SessionRuntimeContext.open(context)) {
            result = wrapped.call("{\"text\":\"hi\"}", ToolContexts.of(null, List.of()));
        }
        long elapsedMillis = (System.nanoTime() - start) / 1_000_000L;

        assertThat(result).isEqualTo(ToolErrors.of(ErrorCode.AGENT_TOOL_TIMEOUT));
        assertThat(elapsedMillis).isLessThan(900L);
    }

    @Test
    void resultIsTruncatedAtUtf8ByteLimitAndExactLimitStaysUntouched() {
        ToolCallback wrapped = ToolRunner.wrap("demo_tool", callback("a".repeat(16384)), TIMEOUT, 16384);
        assertThat(wrapped.call("{}", ToolContexts.of(null, List.of()))).hasSize(16384);

        String emoji = "😀".repeat(6000);
        ToolCallback wrappedEmoji = ToolRunner.wrap("demo_tool", callback(emoji), TIMEOUT, 16384);
        String truncated = wrappedEmoji.call("{}", ToolContexts.of(null, List.of()));

        assertThat(truncated).endsWith("\n[truncated]");
        assertThat(truncated.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(16384);
        assertThat(truncated).doesNotContain("\uFFFD");
    }

    @Test
    void businessExceptionConvertsToStableErrorText() {
        ToolCallback wrapped = ToolRunner.wrap("demo_tool", callback(input -> {
            throw new BusinessException(ErrorCode.AGENT_TOOL_FILE_NOT_FOUND);
        }), TIMEOUT, 16384);

        assertThat(wrapped.call("{}", ToolContexts.of(null, List.of())))
                .isEqualTo(ToolErrors.of(ErrorCode.AGENT_TOOL_FILE_NOT_FOUND));
    }

    @Test
    void unexpectedExceptionConvertsToSystemBusyText() {
        ToolCallback wrapped = ToolRunner.wrap("demo_tool", callback(input -> {
            throw new IllegalStateException("boom");
        }), TIMEOUT, 16384);

        assertThat(wrapped.call("{}", ToolContexts.of(null, List.of())))
                .isEqualTo(ToolErrors.of(ErrorCode.SYSTEM_BUSY));
    }

    @Test
    void nullResultBecomesEmptyStringWithoutMarker() {
        ToolCallback wrapped = ToolRunner.wrap("demo_tool", callback(input -> null), TIMEOUT, 16384);

        assertThat(wrapped.call("{}", ToolContexts.of(null, List.of()))).isEmpty();
    }

    @Test
    void skillUseRecorderIsIsolatedPerCallAndRegisteredByToolCallId() {
        SkillUseMeta first = new SkillUseMeta(1L, "skill-a", 2L, 3, "d", "");
        SkillUseMeta second = new SkillUseMeta(4L, "skill-b", 5L, 6, "d", "");
        int[] index = {0};
        ToolCallback wrapped = ToolRunner.wrap("demo_tool", callback(input -> "ok"), TIMEOUT, 16384);
        // 使用带技能记录的 delegate 单独构造
        ToolCallback recording = new ToolCallback() {
            @Override
            public ToolDefinition getToolDefinition() {
                return wrapped.getToolDefinition();
            }

            @Override
            public ToolMetadata getToolMetadata() {
                return wrapped.getToolMetadata();
            }

            @Override
            public String call(String toolInput) {
                return call(toolInput, null);
            }

            @Override
            public String call(String toolInput, ToolContext toolContext) {
                ToolContexts.skillUseRecorder(toolContext)
                        .record(index[0]++ == 0 ? first : second);
                return "ok";
            }
        };
        ToolCallback decorated = ToolRunner.wrap("demo_tool", recording, TIMEOUT, 16384);
        SessionRuntimeContext.Context context = new SessionRuntimeContext.Context(
                1L, 2L, 3L, "agent", 4L, "model", List.of(), System.nanoTime() + Duration.ofSeconds(10).toNanos(),
                new RuntimeStepCollector(), AgentCompactionConfig.defaultConfig());
        try (SessionRuntimeContext.Scope ignored = SessionRuntimeContext.open(context)) {
            context.beginToolBatch(List.of("call_1", "call_2"));
            decorated.call("{}", ToolContexts.of(null, List.of()));
            decorated.call("{}", ToolContexts.of(null, List.of()));
        }

        assertThat(context.skillUse("call_1")).isEqualTo(first);
        assertThat(context.skillUse("call_2")).isEqualTo(second);
    }
}
