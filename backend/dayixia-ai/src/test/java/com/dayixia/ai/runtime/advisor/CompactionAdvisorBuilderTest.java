package com.dayixia.ai.runtime.advisor;

import com.dayixia.ai.agent.api.enums.CompactionMode;
import com.dayixia.ai.agent.api.enums.CompactionTriggerType;
import com.dayixia.ai.agent.api.model.AgentCompactionConfig;
import com.dayixia.ai.modelconfig.api.enums.ModelProtocol;
import com.dayixia.ai.modelconfig.api.model.ModelCallConfig;
import com.dayixia.ai.runtime.client.ChatClientFactory;
import com.dayixia.ai.runtime.config.ChatProperties;
import com.dayixia.ai.runtime.context.RuntimeStepCollector;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionMemoryAdvisor;
import org.springframework.ai.session.advisor.SessionTurnAdvisor;
import org.springframework.ai.session.compaction.CompactionWindow;
import org.springframework.ai.session.compaction.TokenCountTrigger;
import org.springframework.ai.session.compaction.WindowCompactionStrategy;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 压缩顾问装配测试：阈值换算、模式选择与顾问顺序。
 */
@ExtendWith(MockitoExtension.class)
class CompactionAdvisorBuilderTest {

    @Mock
    private SessionService sessionService;
    @Mock
    private ChatClientFactory chatClientFactory;

    private CompactionAdvisorBuilder builder() {
        return new CompactionAdvisorBuilder(sessionService, chatClientFactory, ChatProperties.defaults());
    }

    private ModelCallConfig model(int context) {
        return new ModelCallConfig(ModelProtocol.OPENAI_COMPATIBLE, "http://localhost", "m", "k",
                null, null, null, Duration.ofSeconds(10), context);
    }

    @Test
    void percentTriggerBuildsOrderedAdvisorsWithComputedThresholdAndSummaryStrategy() {
        when(chatClientFactory.createChatModel(any(), any())).thenReturn(mock(ChatModel.class));
        AgentCompactionConfig config = new AgentCompactionConfig(CompactionTriggerType.CONTEXT_PERCENT, 80,
                CompactionMode.MODEL_SUMMARY, 7, "请总结对话");
        RuntimeStepCollector collector = new RuntimeStepCollector();

        List<Advisor> advisors = builder().build(1L, config, model(262144), collector, System.nanoTime()
                + Duration.ofSeconds(10).toNanos());

        assertThat(advisors).hasSize(4);
        assertThat(advisors.get(0)).isInstanceOf(SessionTurnAdvisor.class);
        assertThat(advisors.get(1)).isInstanceOf(RuntimeToolCallingAdvisor.class);
        assertThat(advisors.get(2)).isInstanceOf(SessionMemoryAdvisor.class);
        assertThat(advisors.get(3)).isInstanceOf(RuntimeUsageCaptureAdvisor.class);
        assertThat(advisors).extracting(Advisor::getOrder).isSorted();
        SessionTurnAdvisor turn = (SessionTurnAdvisor) advisors.get(0);
        TokenCountTrigger trigger = (TokenCountTrigger) ReflectionTestUtils.getField(turn, "compactionTrigger");
        assertThat(trigger.getThreshold()).isEqualTo(209715);
        WindowCompactionStrategy strategy =
                (WindowCompactionStrategy) ReflectionTestUtils.getField(turn, "compactionStrategy");
        assertThat(strategy.getWindow()).isEqualTo(WindowCompactionStrategy.DEFAULT_WINDOW);
        verify(chatClientFactory).createChatModel(any(), any());
    }

    @Test
    void tokenWindowTriggerCreatesWindowStrategyWithoutSummaryModelCall() {
        AgentCompactionConfig config = new AgentCompactionConfig(CompactionTriggerType.TOKEN_COUNT, 24000,
                CompactionMode.WINDOW, 40, "");

        List<Advisor> advisors = builder().build(1L, config, model(262144), new RuntimeStepCollector(),
                System.nanoTime() + Duration.ofSeconds(10).toNanos());

        SessionTurnAdvisor turn = (SessionTurnAdvisor) advisors.get(0);
        TokenCountTrigger trigger = (TokenCountTrigger) ReflectionTestUtils.getField(turn, "compactionTrigger");
        WindowCompactionStrategy strategy =
                (WindowCompactionStrategy) ReflectionTestUtils.getField(turn, "compactionStrategy");
        assertThat(trigger.getThreshold()).isEqualTo(24000);
        assertThat(strategy.getWindow().rule()).isEqualTo(CompactionWindow.Rule.LAST_EVENTS);
        assertThat(strategy.getWindow().size()).isEqualTo(40);
        verify(chatClientFactory, never()).createChatModel(any(), any());
    }

    @Test
    void disabledTriggerRegistersNoCompaction() {
        AgentCompactionConfig config = new AgentCompactionConfig(null, 0, CompactionMode.WINDOW, 40, "");

        List<Advisor> advisors = builder().build(1L, config, model(262144), new RuntimeStepCollector(),
                System.nanoTime() + Duration.ofSeconds(10).toNanos());

        SessionTurnAdvisor turn = (SessionTurnAdvisor) advisors.get(0);
        assertThat(ReflectionTestUtils.getField(turn, "compactionTrigger")).isNull();
        assertThat(ReflectionTestUtils.getField(turn, "compactionStrategy")).isNull();
    }

    @Test
    void percentTriggerRejectsMissingMaxContext() {
        AgentCompactionConfig config = new AgentCompactionConfig(CompactionTriggerType.CONTEXT_PERCENT, 80,
                CompactionMode.WINDOW, 40, "");

        assertThatThrownBy(() -> builder().build(1L, config, model(0), new RuntimeStepCollector(),
                System.nanoTime() + Duration.ofSeconds(10).toNanos()))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_COMPACTION_CONTEXT_REQUIRED));
    }
}
