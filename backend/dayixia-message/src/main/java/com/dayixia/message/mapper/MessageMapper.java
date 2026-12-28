package com.dayixia.message.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dayixia.message.api.enums.MessageChannel;
import com.dayixia.message.entity.SysMessage;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

/**
 * 消息表数据访问。
 *
 * <p>分页与计数由服务层用条件构造器显式追加当前用户、渠道与未读条件；
 * 批量条件更新无法由自动填充生成审计列，按审计例外在语义方法中显式写入，
 * 并注明更新人由调用方传入当前操作人。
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
     * @param operatorId 操作人 ID
     * @return 受影响行数；0 表示已读、不存在或非本人
     */
    @Update("""
            UPDATE sys_message
            SET read_time = #{now}, update_time = #{now}, update_user_id = #{operatorId}
            WHERE id = #{id} AND user_id = #{userId} AND channel = #{channel}
              AND read_time = #{unreadTime} AND is_deleted = 0
            """)
    int markRead(@Param("userId") Long userId,
                 @Param("id") Long id,
                 @Param("channel") MessageChannel channel,
                 @Param("unreadTime") LocalDateTime unreadTime,
                 @Param("now") LocalDateTime now,
                 @Param("operatorId") Long operatorId);

    /**
     * 将当前用户的全部未读平台消息标记为已读。
     *
     * @param userId     当前用户 ID
     * @param channel    渠道
     * @param unreadTime 未读哨兵时间
     * @param now        当前时间
     * @param operatorId 操作人 ID
     * @return 受影响行数
     */
    @Update("""
            UPDATE sys_message
            SET read_time = #{now}, update_time = #{now}, update_user_id = #{operatorId}
            WHERE user_id = #{userId} AND channel = #{channel}
              AND read_time = #{unreadTime} AND is_deleted = 0
            """)
    int markAllRead(@Param("userId") Long userId,
                    @Param("channel") MessageChannel channel,
                    @Param("unreadTime") LocalDateTime unreadTime,
                    @Param("now") LocalDateTime now,
                    @Param("operatorId") Long operatorId);

    /**
     * 按业务对象批量标记未读消息为已读。
     *
     * @param channel    渠道
     * @param bizType    业务类型
     * @param bizId      业务关联 ID
     * @param unreadTime 未读哨兵时间
     * @param now        当前时间
     * @param operatorId 操作人 ID
     * @return 受影响行数
     */
    @Update("""
            UPDATE sys_message
            SET read_time = #{now}, update_time = #{now}, update_user_id = #{operatorId}
            WHERE channel = #{channel} AND biz_type = #{bizType} AND biz_id = #{bizId}
              AND read_time = #{unreadTime} AND is_deleted = 0
            """)
    int markBizRead(@Param("channel") MessageChannel channel,
                    @Param("bizType") String bizType,
                    @Param("bizId") Long bizId,
                    @Param("unreadTime") LocalDateTime unreadTime,
                    @Param("now") LocalDateTime now,
                    @Param("operatorId") Long operatorId);
}
