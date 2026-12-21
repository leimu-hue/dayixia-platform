package com.dayixia.ai.workspace.impl;

import com.dayixia.ai.runtime.config.ChatProperties;
import com.dayixia.ai.workspace.api.SessionSkillCatalog;
import com.dayixia.ai.workspace.api.enums.MessageType;
import com.dayixia.ai.workspace.converter.WorkspaceConverter;
import com.dayixia.ai.workspace.entity.AiMessage;
import com.dayixia.ai.workspace.entity.AiSession;
import com.dayixia.ai.workspace.mapper.AiContextSnapshotMapper;
import com.dayixia.ai.workspace.mapper.AiMessageMapper;
import com.dayixia.ai.workspace.mapper.AiSessionMapper;
import com.dayixia.ai.workspace.support.WorkspaceMessageCodec;
import com.dayixia.ai.workspace.support.WorkspaceMessageWriter;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.common.i18n.MessageHelper;
import com.dayixia.common.tx.TransactionHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证消息服务使用 ChatProperties 的内容上限与标题截断配置。
 */
@ExtendWith(MockitoExtension.class)
class MessageServiceImplTest {

    @Mock
    private AiMessageMapper messageMapper;
    @Mock
    private AiSessionMapper sessionMapper;
    @Mock
    private AiContextSnapshotMapper snapshotMapper;
    @Mock
    private WorkspaceConverter converter;
    @Mock
    private WorkspaceMessageCodec messageCodec;
    @Mock
    private WorkspaceMessageWriter messageWriter;
    @Mock
    private SessionSkillCatalog sessionSkillCatalog;
    @Mock
    private MessageHelper messageHelper;
    @Mock
    private TransactionHelper transactionHelper;

    private MessageServiceImpl service;

    @BeforeEach
    void setUp() {
        ChatProperties properties = new ChatProperties(null, null, null, 32, 3, null, null, null);
        service = new MessageServiceImpl(messageMapper, sessionMapper, snapshotMapper, converter, messageCodec,
                messageWriter, properties, sessionSkillCatalog, messageHelper, transactionHelper);
    }

    @Test
    void appendUserRejectsContentOverConfiguredByteLimit() {
        assertThatThrownBy(() -> service.appendUser(1L, 1L, "a".repeat(33), null))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.MSG_CONTENT_TOO_LONG);
    }

    @Test
    void appendUserTruncatesGeneratedTitleByConfiguredCodePoints() {
        AiSession session = new AiSession();
        session.setId(1L);
        session.setTitle("新会话");
        when(sessionMapper.selectById(1L)).thenReturn(session);
        AiMessage message = new AiMessage();
        message.setId(2L);
        message.setCreateTime(LocalDateTime.of(2026, 12, 20, 10, 0));
        when(converter.newMessage(1L, MessageType.USER_INPUT)).thenReturn(message);
        when(converter.toSessionLastMessageAndTitlePatch(eq(1L), any(LocalDateTime.class), any()))
                .thenReturn(new AiSession());
        when(transactionHelper.executeInTransaction(any()))
                .thenAnswer(invocation -> ((Supplier<?>) invocation.getArgument(0)).get());

        service.appendUser(1L, 1L, "😀😀😀😀", null);

        verify(converter).toSessionLastMessageAndTitlePatch(eq(1L), any(LocalDateTime.class), eq("😀😀😀"));
        verify(messageMapper).insert(message);
    }
}
