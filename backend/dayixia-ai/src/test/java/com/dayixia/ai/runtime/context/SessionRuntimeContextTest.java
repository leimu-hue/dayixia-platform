package com.dayixia.ai.runtime.context;

import com.dayixia.ai.agent.api.model.AgentCompactionConfig;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

class SessionRuntimeContextTest {

    @Test
    void callBindsContextAndRestoresAfterReturn() {
        SessionRuntimeContext.Context outer = context(1L);
        SessionRuntimeContext.Context inner = context(2L);

        String observed = SessionRuntimeContext.call(outer, () -> {
            assertThat(SessionRuntimeContext.current()).contains(outer);
            SessionRuntimeContext.Context nested = SessionRuntimeContext.call(inner, () -> {
                assertThat(SessionRuntimeContext.current()).contains(inner);
                return inner;
            });
            assertThat(nested).isSameAs(inner);
            assertThat(SessionRuntimeContext.current()).contains(outer);
            return outer.agentName();
        });

        assertThat(observed).isEqualTo("agent-1");
        assertThat(SessionRuntimeContext.current()).isEmpty();
    }

    @Test
    void exceptionStillRestoresPreviousBinding() {
        SessionRuntimeContext.Context context = context(1L);

        assertThatExceptionOfType(IllegalStateException.class)
                .isThrownBy(() -> SessionRuntimeContext.run(context, () -> {
                    assertThat(SessionRuntimeContext.current()).contains(context);
                    throw new IllegalStateException("boom");
                }))
                .withMessage("boom");
        assertThat(SessionRuntimeContext.current()).isEmpty();
    }

    private static SessionRuntimeContext.Context context(long sessionId) {
        return new SessionRuntimeContext.Context(sessionId, 2L, 3L, "agent-" + sessionId, 4L, "model",
                List.of(), System.nanoTime() + 10_000_000_000L, new RuntimeStepCollector(),
                AgentCompactionConfig.defaultConfig());
    }
}
