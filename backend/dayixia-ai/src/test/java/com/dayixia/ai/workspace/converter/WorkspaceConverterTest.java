package com.dayixia.ai.workspace.converter;

import com.dayixia.ai.runtime.api.enums.ChatHistoryItemType;
import com.dayixia.ai.workspace.api.enums.MessageStatus;
import com.dayixia.ai.workspace.api.enums.MessageType;
import com.dayixia.ai.workspace.api.enums.ProjectInitSource;
import com.dayixia.ai.workspace.api.enums.ProjectInitStatus;
import com.dayixia.ai.workspace.api.enums.SessionStatus;
import com.dayixia.ai.workspace.api.model.MessageVO;
import com.dayixia.ai.workspace.api.model.ProjectDetail;
import com.dayixia.ai.workspace.api.model.SessionVO;
import com.dayixia.ai.workspace.entity.AiMessage;
import com.dayixia.ai.workspace.entity.AiProject;
import com.dayixia.ai.workspace.entity.AiSession;
import com.dayixia.ai.workspace.support.WorkspaceMessageCodec;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 工作区 MapStruct 转换测试：空值兜底、时间格式、工具结果截断与局部更新字段隔离。
 */
class WorkspaceConverterTest {

    private final WorkspaceConverter converter = new WorkspaceConverterImpl(
            new WorkspaceMessageCodec(JsonMapper.builder().build()));

    @Test
    void toSessionVO_formatsNullAndTimes() {
        AiSession session = new AiSession();
        session.setId(3L);
        session.setStatus(SessionStatus.ACTIVE);
        session.setCreateTime(LocalDateTime.of(2026, 12, 19, 10, 0, 0));

        SessionVO vo = converter.toSessionVO(session);

        assertThat(vo.id()).isEqualTo(3L);
        assertThat(vo.title()).isEmpty();
        assertThat(vo.status()).isEqualTo("ACTIVE");
        assertThat(vo.lastMessageAt()).isNull();
        assertThat(vo.createTime()).isEqualTo("2026-12-19 10:00:00");
        assertThat(vo.updateTime()).isEmpty();
    }

    @Test
    void toMessageVO_truncatesToolResultAndParsesJsonFields() {
        AiMessage message = new AiMessage();
        message.setId(9L);
        message.setMessageType(MessageType.TOOL_RESULT);
        message.setStatus(MessageStatus.SUCCESS);
        message.setContent("abcdefghijklmnopqrstuvwxyz");
        message.setToolCalls("[{\"id\":\"c1\",\"name\":\"read_file\",\"arguments\":\"{}\"}]");
        message.setNoticeData("{\"k\":\"v\"}");
        message.setCreateTime(LocalDateTime.of(2026, 12, 19, 11, 0, 0));

        MessageVO vo = converter.toMessageVO(message, 13);

        assertThat(vo.type()).isEqualTo("TOOL_RESULT");
        assertThat(vo.truncated()).isTrue();
        assertThat(vo.content()).isEqualTo("a\n[truncated]");
        assertThat(vo.toolCalls()).hasSize(1);
        assertThat(vo.toolCalls().get(0).name()).isEqualTo("read_file");
        assertThat(vo.noticeData()).containsEntry("k", "v");
        assertThat(vo.errorCode()).isZero();
        assertThat(vo.skillId()).isZero();
        assertThat(vo.createTime()).isEqualTo("2026-12-19 11:00:00");
    }

    @Test
    void toHistoryMessage_keepsPlainTextArgumentsAndSkillDefaults() {
        AiMessage row = new AiMessage();
        row.setId(5L);

        var history = converter.toHistoryMessage(row, ChatHistoryItemType.USER, "hello", List.of(), "", "", false, "", Map.of());

        assertThat(history.kind()).isEqualTo(ChatHistoryItemType.USER);
        assertThat(history.content()).isEqualTo("hello");
        assertThat(history.skillId()).isZero();
        assertThat(history.skillName()).isEmpty();
        assertThat(history.skillVersionId()).isZero();
        assertThat(history.skillRevision()).isZero();
    }

    @Test
    void toProjectDetail_formatsCodesAndZeroDefaults() {
        AiProject project = new AiProject();
        project.setId(7L);
        project.setName("demo");
        project.setInitSource(ProjectInitSource.BLANK);
        project.setInitStatus(ProjectInitStatus.READY);

        ProjectDetail detail = converter.toProjectDetail(project, 2, 11L, "");

        assertThat(detail.id()).isEqualTo(7L);
        assertThat(detail.initSource()).isEqualTo("BLANK");
        assertThat(detail.initStatus()).isEqualTo("READY");
        assertThat(detail.sessionCount()).isEqualTo(2);
        assertThat(detail.activeSessionId()).isEqualTo(11L);
        assertThat(detail.initErrorCode()).isZero();
        assertThat(detail.initError()).isEmpty();
    }

    @Test
    void patches_onlySetRequestedFields() {
        AiSession lastMessagePatch = converter.toSessionLastMessagePatch(1L, LocalDateTime.of(2026, 12, 19, 12, 8, 0));
        AiSession generatingPatch = converter.toSessionGeneratingPatch(false, "", null);
        AiMessage messagePatch = converter.toStreamingContentPatch("next", 2);

        assertThat(lastMessagePatch.getId()).isEqualTo(1L);
        assertThat(lastMessagePatch.getGenerating()).isNull();
        assertThat(lastMessagePatch.getStatus()).isNull();
        assertThat(generatingPatch.getGenerating()).isFalse();
        assertThat(generatingPatch.getGeneratingToken()).isEmpty();
        assertThat(generatingPatch.getGeneratingSince()).isNull();
        assertThat(generatingPatch.getId()).isNull();
        assertThat(messagePatch.getContent()).isEqualTo("next");
        assertThat(messagePatch.getContentVersion()).isEqualTo(2);
        assertThat(messagePatch.getStatus()).isNull();
    }

    @Test
    void newSessionAndGeneratingPatchCarryToken() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 21, 10, 0, 0);
        AiSession created = converter.newSession(2L, "标题", 3L, now);
        AiSession patch = converter.toSessionGeneratingPatch(true, "token-1", now);

        assertThat(created.getGeneratingToken()).isEmpty();
        assertThat(created.getGenerating()).isFalse();
        assertThat(patch.getGenerating()).isTrue();
        assertThat(patch.getGeneratingToken()).isEqualTo("token-1");
        assertThat(patch.getGeneratingSince()).isEqualTo(now);
    }

    @Test
    void newProjectCarriesEntryChannelAccount() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 21, 10, 0, 0);
        AiProject project = converter.newProject(5L, 9L, "项目", "描述", ProjectInitSource.BLANK,
                ProjectInitStatus.READY, "", now);

        assertThat(project.getWorkspaceId()).isEqualTo(5L);
        assertThat(project.getChannelAccountId()).isEqualTo(9L);
        assertThat(project.getName()).isEqualTo("项目");
        assertThat(project.getInitSourceUrl()).isEmpty();
        assertThat(project.getInitClaimExpiresAt()).isEqualTo(now);
    }

    @Test
    void projectRetryPatchResetsClaimAndExpiry() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 21, 10, 0, 0);
        AiProject patch = converter.toProjectRetryPatch(7L, 3, now);

        assertThat(patch.getInitStatus()).isEqualTo(ProjectInitStatus.IMPORTING);
        assertThat(patch.getInitAttempts()).isEqualTo(3);
        assertThat(patch.getInitClaimToken()).isEmpty();
        assertThat(patch.getInitClaimExpiresAt()).isEqualTo(now);
    }

    @Test
    void newMessage_initializesEmptyDefaults() {
        AiMessage message = converter.newMessage(2L, MessageType.USER_INPUT);

        assertThat(message.getSessionId()).isEqualTo(2L);
        assertThat(message.getMessageType()).isEqualTo(MessageType.USER_INPUT);
        assertThat(message.getNoticeData()).isEqualTo("{}");
        assertThat(message.getStatus()).isEqualTo(MessageStatus.SUCCESS);
        assertThat(message.getToolCalls()).isEqualTo("[]");
        assertThat(message.getSkillId()).isZero();
        assertThat(message.getErrorMessage()).isEmpty();
    }
}
