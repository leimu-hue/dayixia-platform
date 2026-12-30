package com.dayixia.ai.workspace.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dayixia.ai.workspace.entity.AiSession;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

/**
 * 会话数据访问。
 */
public interface AiSessionMapper extends BaseMapper<AiSession> {

    /**
     * 递增会话事件版本并更新最近消息时间。
     *
     * @param sessionId   会话 ID
     * @param messageTime 最近消息时间
     * @return 更新行数
     */
    @Update("UPDATE ai_session SET event_version = event_version + 1, last_message_at = #{messageTime} "
            + "WHERE id = #{sessionId} AND is_deleted = 0")
    int increaseEventVersionAndLastMessageAt(@Param("sessionId") Long sessionId,
                                             @Param("messageTime") LocalDateTime messageTime);

    /**
     * 递增会话事件版本。
     *
     * @param sessionId 会话 ID
     * @return 更新行数
     */
    @Update("UPDATE ai_session SET event_version = event_version + 1 WHERE id = #{sessionId} AND is_deleted = 0")
    int increaseEventVersion(@Param("sessionId") Long sessionId);

    /**
     * 按期望版本条件递增会话事件版本。
     *
     * @param sessionId       会话 ID
     * @param expectedVersion 期望事件版本
     * @return 更新行数
     */
    @Update("UPDATE ai_session SET event_version = event_version + 1 "
            + "WHERE id = #{sessionId} AND is_deleted = 0 AND event_version = #{expectedVersion}")
    int casIncreaseEventVersion(@Param("sessionId") Long sessionId,
                                @Param("expectedVersion") long expectedVersion);

    /**
     * 更新会话活跃上下文快照。
     *
     * @param sessionId  会话 ID
     * @param snapshotId 快照 ID
     * @return 更新行数
     */
    @Update("UPDATE ai_session SET active_context_snapshot_id = #{snapshotId} "
            + "WHERE id = #{sessionId} AND is_deleted = 0")
    int updateActiveContextSnapshot(@Param("sessionId") Long sessionId, @Param("snapshotId") Long snapshotId);
}
