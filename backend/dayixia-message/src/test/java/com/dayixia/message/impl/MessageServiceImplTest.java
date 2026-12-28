package com.dayixia.message.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.OperatorProvider;
import com.dayixia.common.PageResult;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.message.api.enums.MessageBizType;
import com.dayixia.message.api.enums.MessageChannel;
import com.dayixia.message.api.enums.MessageSendStatus;
import com.dayixia.message.api.model.MessageVO;
import com.dayixia.message.converter.MessageConverter;
import com.dayixia.message.entity.SysMessage;
import com.dayixia.message.mapper.MessageMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MessageServiceImplTest {

    @Mock
    private MessageMapper messageMapper;
    @Mock
    private OperatorProvider operatorProvider;
    private final MessageConverter messageConverter = new MessageConverter();
    private MessageServiceImpl messageService;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "test"), SysMessage.class);
    }

    @BeforeEach
    void setUp() {
        messageService = new MessageServiceImpl(messageMapper, messageConverter, operatorProvider);
    }

    @Test
    void createForUser_platformChannel_marksSentWithCurrentTime() {
        messageService.createForUser(2L, MessageChannel.PLATFORM, MessageBizType.USER_APPROVED.code(), 2L,
                "标题", "正文");

        ArgumentCaptor<SysMessage> captor = ArgumentCaptor.forClass(SysMessage.class);
        verify(messageMapper).insert(captor.capture());
        SysMessage message = captor.getValue();
        assertThat(message.getUserId()).isEqualTo(2L);
        assertThat(message.getChannel()).isEqualTo(MessageChannel.PLATFORM);
        assertThat(message.getBizType()).isEqualTo("USER_APPROVED");
        assertThat(message.getBizId()).isEqualTo(2L);
        assertThat(message.getReadTime()).isEqualTo(MessageConverter.UNREAD_TIME);
        assertThat(message.getSendStatus()).isEqualTo(MessageSendStatus.SENT);
        assertThat(message.getSendTime()).isAfter(LocalDateTime.now().minusMinutes(1));
    }

    @Test
    void createForUser_nonPlatformChannel_staysPending() {
        messageService.createForUser(2L, MessageChannel.EMAIL, MessageBizType.USER_APPROVED.code(), 2L,
                "标题", "正文");

        ArgumentCaptor<SysMessage> captor = ArgumentCaptor.forClass(SysMessage.class);
        verify(messageMapper).insert(captor.capture());
        SysMessage message = captor.getValue();
        assertThat(message.getSendStatus()).isEqualTo(MessageSendStatus.PENDING);
        assertThat(message.getSendTime()).isEqualTo(MessageConverter.UNREAD_TIME);
    }

    @Test
    void createForUsers_deduplicatesAndSkipsNulls() {
        messageService.createForUsers(java.util.Arrays.asList(1L, 2L, 1L, null), MessageChannel.PLATFORM,
                MessageBizType.USER_REVIEW_PENDING.code(), 9L, "t", "c");

        verify(messageMapper, times(2)).insert(any(SysMessage.class));
    }

    @Test
    void createForUsers_empty_doesNothing() {
        messageService.createForUsers(List.of(), MessageChannel.PLATFORM, "T", 1L, "t", "c");
        verifyNoInteractions(messageMapper);
    }

    @Test
    void pageForUser_normalizesAndMaps() {
        SysMessage message = new SysMessage();
        message.setId(11L);
        message.setChannel(MessageChannel.PLATFORM);
        message.setBizType("USER_APPROVED");
        message.setBizId(2L);
        message.setTitle("t");
        message.setContent("c");
        message.setReadTime(MessageConverter.UNREAD_TIME);
        message.setCreateTime(LocalDateTime.of(2026, 12, 27, 11, 0, 0));
        Page<SysMessage> page = new Page<>(1, 100);
        page.setRecords(List.of(message));
        page.setTotal(1);
        when(messageMapper.selectPage(any(), any())).thenReturn(page);

        PageResult<MessageVO> result = messageService.pageForUser(2L, 0, 100);

        assertThat(result.page()).isEqualTo(1);
        assertThat(result.size()).isEqualTo(100);
        assertThat(result.total()).isEqualTo(1);
        assertThat(result.list()).hasSize(1);
        assertThat(result.list().get(0).read()).isFalse();
        assertThat(result.list().get(0).createTime()).isEqualTo("2026-12-27 11:00:00");
    }

    @Test
    void countUnread_returnsCount() {
        when(messageMapper.selectCount(any())).thenReturn(3L);
        assertThat(messageService.countUnread(2L)).isEqualTo(3L);
    }

    @Test
    void markRead_nullId_rejected() {
        assertThatThrownBy(() -> messageService.markRead(2L, null))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        verifyNoInteractions(messageMapper);
    }

    @Test
    void markRead_usesCurrentOperatorAndIgnoresAffectedRows() {
        when(operatorProvider.currentUserId()).thenReturn(7L);
        when(messageMapper.markRead(eq(2L), eq(11L), eq(MessageChannel.PLATFORM),
                eq(MessageConverter.UNREAD_TIME), any(LocalDateTime.class), eq(7L))).thenReturn(0);

        messageService.markRead(2L, 11L);

        verify(messageMapper).markRead(eq(2L), eq(11L), eq(MessageChannel.PLATFORM),
                eq(MessageConverter.UNREAD_TIME), any(LocalDateTime.class), eq(7L));
    }

    @Test
    void markAllRead_usesCurrentOperator() {
        when(operatorProvider.currentUserId()).thenReturn(7L);

        messageService.markAllRead(2L);

        verify(messageMapper).markAllRead(eq(2L), eq(MessageChannel.PLATFORM),
                eq(MessageConverter.UNREAD_TIME), any(LocalDateTime.class), eq(7L));
    }

    @Test
    void markBizRead_skipsInvalidInput() {
        messageService.markBizRead(null, "T", 1L);
        messageService.markBizRead(MessageChannel.PLATFORM, " ", 1L);
        messageService.markBizRead(MessageChannel.PLATFORM, "T", null);
        verifyNoInteractions(messageMapper);
    }

    @Test
    void markBizRead_updatesByBusinessObject() {
        when(operatorProvider.currentUserId()).thenReturn(7L);

        messageService.markBizRead(MessageChannel.PLATFORM, "USER_REVIEW_PENDING", 9L);

        verify(messageMapper).markBizRead(eq(MessageChannel.PLATFORM), eq("USER_REVIEW_PENDING"), eq(9L),
                eq(MessageConverter.UNREAD_TIME), any(LocalDateTime.class), eq(7L));
    }

    @Test
    void markRead_nullOperator_defaultsToZero() {
        when(operatorProvider.currentUserId()).thenReturn(null);

        messageService.markRead(2L, 11L);

        verify(messageMapper).markRead(eq(2L), eq(11L), eq(MessageChannel.PLATFORM),
                eq(MessageConverter.UNREAD_TIME), any(LocalDateTime.class), eq(0L));
    }

    @Test
    void enumCodesMatchContract() {
        assertThat(MessageBizType.USER_REVIEW_PENDING.code()).isEqualTo("USER_REVIEW_PENDING");
        assertThat(MessageBizType.USER_APPROVED.code()).isEqualTo("USER_APPROVED");
        assertThat(MessageChannel.PLATFORM.code()).isEqualTo("PLATFORM");
    }
}
