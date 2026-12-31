package com.dayixia.message.mapper;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dayixia.message.api.enums.MessageChannel;
import com.dayixia.message.entity.SysMessage;

import java.time.LocalDateTime;

/**
 * 消息表数据访问。
 *
 * <p>分页与计数由服务层用条件构造器显式追加当前用户、渠道与未读条件；
 * 条件更新以实体补丁加条件构造器表达，审计列由全局填充写入，逻辑删除条件自动追加。
 */
public interface MessageMapper extends BaseMapper<SysMessage> {

    /**
     * 将当前用户的一条未读平台消息标记为已读。
     *
     * @param userId     当前用户 ID
     * @param id         消息 ID
     * @param channel    渠道
     * @param unreadTime 未读哨兵时间
     * @param now        当前时间
     * @return 受影响行数；0 表示已读、不存在或非本人
     */
    default int markRead(Long userId, Long id, MessageChannel channel,
                         LocalDateTime unreadTime, LocalDateTime now) {
        SysMessage patch = new SysMessage();
        patch.setReadTime(now);
        return update(patch, new LambdaUpdateWrapper<SysMessage>()
                .eq(SysMessage::getId, id)
                .eq(SysMessage::getUserId, userId)
                .eq(SysMessage::getChannel, channel)
                .eq(SysMessage::getReadTime, unreadTime));
    }

    /**
     * 将当前用户的全部未读平台消息标记为已读。
     *
     * @param userId     当前用户 ID
     * @param channel    渠道
     * @param unreadTime 未读哨兵时间
     * @param now        当前时间
     * @return 受影响行数
     */
    default int markAllRead(Long userId, MessageChannel channel,
                            LocalDateTime unreadTime, LocalDateTime now) {
        SysMessage patch = new SysMessage();
        patch.setReadTime(now);
        return update(patch, new LambdaUpdateWrapper<SysMessage>()
                .eq(SysMessage::getUserId, userId)
                .eq(SysMessage::getChannel, channel)
                .eq(SysMessage::getReadTime, unreadTime));
    }

    /**
     * 按业务对象批量标记未读消息为已读。
     *
     * @param channel    渠道
     * @param bizType    业务类型
     * @param bizId      业务关联 ID
     * @param unreadTime 未读哨兵时间
     * @param now        当前时间
     * @return 受影响行数
     */
    default int markBizRead(MessageChannel channel, String bizType, Long bizId,
                            LocalDateTime unreadTime, LocalDateTime now) {
        SysMessage patch = new SysMessage();
        patch.setReadTime(now);
        return update(patch, new LambdaUpdateWrapper<SysMessage>()
                .eq(SysMessage::getChannel, channel)
                .eq(SysMessage::getBizType, bizType)
                .eq(SysMessage::getBizId, bizId)
                .eq(SysMessage::getReadTime, unreadTime));
    }
}
