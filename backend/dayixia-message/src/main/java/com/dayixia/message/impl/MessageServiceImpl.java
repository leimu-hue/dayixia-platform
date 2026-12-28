package com.dayixia.message.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.dayixia.common.OperatorProvider;
import com.dayixia.common.PageParams;
import com.dayixia.common.PageResult;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.common.ErrorCode;
import com.dayixia.message.api.MessageService;
import com.dayixia.message.api.enums.MessageChannel;
import com.dayixia.message.api.enums.MessageSendStatus;
import com.dayixia.message.api.model.MessageVO;
import com.dayixia.message.converter.MessageConverter;
import com.dayixia.message.entity.SysMessage;
import com.dayixia.message.mapper.MessageMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * 平台消息契约实现。
 */
@Service("platformMessageService")
@RequiredArgsConstructor
public class MessageServiceImpl implements MessageService {

    private final MessageMapper messageMapper;
    private final MessageConverter messageConverter;
    private final OperatorProvider operatorProvider;

    @Override
    @Transactional
    public void createForUser(Long userId, MessageChannel channel, String bizType, Long bizId,
                              String title, String content) {
        LocalDateTime now = LocalDateTime.now();
        SysMessage message = new SysMessage();
        message.setUserId(userId);
        message.setChannel(channel);
        message.setBizType(bizType);
        message.setBizId(bizId);
        message.setTitle(title);
        message.setContent(content);
        message.setReadTime(MessageConverter.UNREAD_TIME);
        if (channel == MessageChannel.PLATFORM) {
            message.setSendStatus(MessageSendStatus.SENT);
            message.setSendTime(now);
        } else {
            message.setSendStatus(MessageSendStatus.PENDING);
            message.setSendTime(MessageConverter.UNREAD_TIME);
        }
        messageMapper.insert(message);
    }

    @Override
    @Transactional
    public void createForUsers(Collection<Long> userIds, MessageChannel channel, String bizType, Long bizId,
                               String title, String content) {
        if (userIds == null || userIds.isEmpty()) {
            return;
        }
        userIds.stream()
                .filter(Objects::nonNull)
                .distinct()
                .forEach(userId -> createForUser(userId, channel, bizType, bizId, title, content));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<MessageVO> pageForUser(Long userId, int page, int size) {
        PageParams params = PageParams.normalize(page, size);
        LambdaQueryWrapper<SysMessage> wrapper = new LambdaQueryWrapper<SysMessage>()
                .select(SysMessage::getId, SysMessage::getChannel, SysMessage::getBizType, SysMessage::getBizId,
                        SysMessage::getTitle, SysMessage::getContent, SysMessage::getReadTime,
                        SysMessage::getCreateTime)
                .eq(SysMessage::getUserId, userId)
                .eq(SysMessage::getChannel, MessageChannel.PLATFORM)
                .orderByDesc(SysMessage::getCreateTime)
                .orderByDesc(SysMessage::getId);
        IPage<SysMessage> result = messageMapper.selectPage(new Page<>(params.page(), params.size()), wrapper);
        List<MessageVO> list = result.getRecords().stream().map(messageConverter::toVO).toList();
        return new PageResult<>(result.getTotal(), params.page(), params.size(), list);
    }

    @Override
    @Transactional(readOnly = true)
    public long countUnread(Long userId) {
        Long count = messageMapper.selectCount(new LambdaQueryWrapper<SysMessage>()
                .eq(SysMessage::getUserId, userId)
                .eq(SysMessage::getChannel, MessageChannel.PLATFORM)
                .eq(SysMessage::getReadTime, MessageConverter.UNREAD_TIME));
        return count == null ? 0L : count;
    }

    @Override
    @Transactional
    public void markRead(Long userId, Long messageId) {
        if (messageId == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "id");
        }
        Long operatorId = currentOperatorId();
        messageMapper.markRead(userId, messageId, MessageChannel.PLATFORM,
                MessageConverter.UNREAD_TIME, LocalDateTime.now(), operatorId);
    }

    @Override
    @Transactional
    public void markAllRead(Long userId) {
        Long operatorId = currentOperatorId();
        messageMapper.markAllRead(userId, MessageChannel.PLATFORM,
                MessageConverter.UNREAD_TIME, LocalDateTime.now(), operatorId);
    }

    @Override
    @Transactional
    public void markBizRead(MessageChannel channel, String bizType, Long bizId) {
        if (channel == null || bizType == null || bizType.isBlank() || bizId == null) {
            return;
        }
        Long operatorId = currentOperatorId();
        messageMapper.markBizRead(channel, bizType, bizId,
                MessageConverter.UNREAD_TIME, LocalDateTime.now(), operatorId);
    }

    private Long currentOperatorId() {
        Long operatorId = operatorProvider.currentUserId();
        return operatorId == null ? 0L : operatorId;
    }
}
