package com.dayixia.message.api;

import com.dayixia.common.PageResult;
import com.dayixia.message.api.enums.MessageChannel;
import com.dayixia.message.api.model.MessageVO;

import java.util.Collection;

/**
 * 平台消息契约：写入、当前用户分页与未读数查询、各类已读。
 */
public interface MessageService {

    /**
     * 给单个用户写入一条消息。
     *
     * @param userId  收件用户 ID
     * @param channel 发送渠道
     * @param bizType 业务类型
     * @param bizId   业务关联 ID
     * @param title   标题
     * @param content 正文
     */
    void createForUser(Long userId, MessageChannel channel, String bizType, Long bizId, String title, String content);

    /**
     * 给多个用户各写入一条消息。
     *
     * @param userIds 收件用户 ID 集合
     * @param channel 发送渠道
     * @param bizType 业务类型
     * @param bizId   业务关联 ID
     * @param title   标题
     * @param content 正文
     */
    void createForUsers(Collection<Long> userIds, MessageChannel channel, String bizType, Long bizId,
                        String title, String content);

    /**
     * 分页查询当前用户的平台消息，按创建时间倒序、主键倒序。
     *
     * @param userId 当前用户 ID
     * @param page   页码
     * @param size   页大小
     * @return 分页结构
     */
    PageResult<MessageVO> pageForUser(Long userId, int page, int size);

    /**
     * 统计当前用户的平台未读消息数。
     *
     * @param userId 当前用户 ID
     * @return 未读数量
     */
    long countUnread(Long userId);

    /**
     * 标记当前用户的一条消息已读，重复标记或未命中幂等返回。
     *
     * @param userId    当前用户 ID
     * @param messageId 消息 ID
     */
    void markRead(Long userId, Long messageId);

    /**
     * 标记当前用户全部未读平台消息已读。
     *
     * @param userId 当前用户 ID
     */
    void markAllRead(Long userId);

    /**
     * 按业务对象批量标记未读消息已读。
     *
     * @param channel 渠道
     * @param bizType 业务类型
     * @param bizId   业务关联 ID
     */
    void markBizRead(MessageChannel channel, String bizType, Long bizId);
}
