package com.dayixia.server.chat;

import com.dayixia.ai.agent.api.AgentSpecProvider;
import com.dayixia.ai.agent.api.model.AgentSpec;
import com.dayixia.ai.runtime.api.ChatRoundRunner;
import com.dayixia.ai.runtime.config.ChatProperties;
import com.dayixia.ai.workspace.api.MessageService;
import com.dayixia.ai.workspace.api.ProjectFileService;
import com.dayixia.ai.workspace.api.ProjectService;
import com.dayixia.ai.workspace.api.SessionService;
import com.dayixia.ai.workspace.api.SessionSkillService;
import com.dayixia.ai.workspace.api.enums.SessionStatus;
import com.dayixia.ai.workspace.api.model.MessageVO;
import com.dayixia.ai.workspace.api.model.ProjectDetail;
import com.dayixia.ai.workspace.api.model.SessionRef;
import com.dayixia.ai.workspace.api.model.UserAppendResult;
import com.dayixia.ai.workspace.entity.AiMessage;
import com.dayixia.ai.workspace.service.ModelUsageEventService;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.claim.ClaimGrant;
import com.dayixia.common.claim.ClaimTokenGranter;
import com.dayixia.common.enums.ClaimDomain;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.common.i18n.MessageHelper;
import com.dayixia.server.chat.model.MessageSendResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 会话发送请求凭证生命周期测试（对应测试计划 2.3 与 2.10 统一授予结果消费）。
 */
@ExtendWith(MockitoExtension.class)
class ProjectChatServiceTest {

    private static final String TOKEN = "11111111-1111-1111-1111-111111111111";
    private static final LocalDateTime GRANTED_AT = LocalDateTime.of(2026, 12, 21, 10, 0, 0);

    @Mock
    private ProjectService projectService;
    @Mock
    private SessionService sessionService;
    @Mock
    private MessageService messageService;
    @Mock
    private ModelUsageEventService modelUsageEventService;
    @Mock
    private ProjectFileService projectFileService;
    @Mock
    private SessionSkillService sessionSkillService;
    @Mock
    private AgentSpecProvider agentSpecProvider;
    @Mock
    private ChatRoundRunner chatRoundRunner;
    @Mock
    private ChatProperties chatProperties;
    @Mock
    private MessageHelper messageHelper;
    @Mock
    private ObjectMapper objectMapper;
    @Mock
    private ClaimTokenGranter claimTokenGranter;

    private ProjectChatService service;

    @BeforeEach
    void setUp() {
        service = new ProjectChatService(projectService, sessionService, messageService, modelUsageEventService,
                projectFileService, sessionSkillService, agentSpecProvider, chatRoundRunner, chatProperties,
                messageHelper, objectMapper, claimTokenGranter);
    }

    private void stubReadyProjectAndSession() {
        when(projectService.getOwned(1L, 2L)).thenReturn(new ProjectDetail(
                2L, "demo", "", "BLANK", "READY", 1, 10L, 0, "", "", ""));
        when(sessionService.requireActive(1L, 2L, 10L)).thenReturn(new SessionRef(10L, 2L, 3L, SessionStatus.ACTIVE));
        when(chatProperties.maxContentBytes()).thenReturn(32_768);
        when(chatProperties.staleAfter()).thenReturn(Duration.ofMinutes(10));
    }

    @Test
    void send_usesUnifiedGrantTokenAndReleasesWithSameToken() {
        stubReadyProjectAndSession();
        when(chatProperties.toolResultMaxBytes()).thenReturn(16_384);
        ClaimGrant grant = new ClaimGrant(TOKEN, GRANTED_AT, GRANTED_AT.plusMinutes(10));
        when(claimTokenGranter.grant(ClaimDomain.SESSION_GENERATING)).thenReturn(grant);
        when(sessionService.tryAcquireGenerating(10L, TOKEN, GRANTED_AT, Duration.ofMinutes(10))).thenReturn(true);
        AgentSpec spec = new AgentSpec(5L, "agent", "prompt", 7L, "model", List.of(), List.of(), "", List.of(),
                List.of());
        when(agentSpecProvider.resolveByChannelAccountId(3L)).thenReturn(spec);
        when(messageService.appendUser(10L, 1L, "hello", null))
                .thenReturn(new UserAppendResult(new AiMessage(), true));
        when(messageService.replayByIdempotencyKey(eq(10L), isNull(), anyInt()))
                .thenReturn(List.<MessageVO>of());

        MessageSendResult result = service.send(1L, 2L, 10L, "  hello  ", null);

        assertThat(result.messages()).isEmpty();
        verify(claimTokenGranter).grant(ClaimDomain.SESSION_GENERATING);
        verify(sessionService).tryAcquireGenerating(10L, TOKEN, GRANTED_AT, Duration.ofMinutes(10));
        verify(sessionService).releaseGenerating(10L, TOKEN);
    }

    @Test
    void send_acquireFailed_returnsSessionGeneratingWithoutRelease() {
        stubReadyProjectAndSession();
        ClaimGrant grant = new ClaimGrant(TOKEN, GRANTED_AT, GRANTED_AT.plusMinutes(10));
        when(claimTokenGranter.grant(ClaimDomain.SESSION_GENERATING)).thenReturn(grant);
        when(sessionService.tryAcquireGenerating(10L, TOKEN, GRANTED_AT, Duration.ofMinutes(10))).thenReturn(false);

        assertThatThrownBy(() -> service.send(1L, 2L, 10L, "hello", null))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SESSION_GENERATING));
        verify(sessionService, never()).releaseGenerating(any(), any());
    }

    @Test
    void send_releaseFailureDoesNotOverrideBusinessException() {
        stubReadyProjectAndSession();
        ClaimGrant grant = new ClaimGrant(TOKEN, GRANTED_AT, GRANTED_AT.plusMinutes(10));
        when(claimTokenGranter.grant(ClaimDomain.SESSION_GENERATING)).thenReturn(grant);
        when(sessionService.tryAcquireGenerating(10L, TOKEN, GRANTED_AT, Duration.ofMinutes(10))).thenReturn(true);
        AgentSpec spec = new AgentSpec(5L, "agent", "prompt", 7L, "model", List.of(), List.of(), "", List.of(),
                List.of());
        when(agentSpecProvider.resolveByChannelAccountId(3L)).thenReturn(spec);
        when(messageService.appendUser(10L, 1L, "hello", null))
                .thenThrow(new BusinessException(ErrorCode.SYSTEM_BUSY));
        doThrow(new RuntimeException("release down")).when(sessionService).releaseGenerating(10L, TOKEN);

        assertThatThrownBy(() -> service.send(1L, 2L, 10L, "hello", null))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SYSTEM_BUSY));
        verify(sessionService).releaseGenerating(10L, TOKEN);
    }
}
