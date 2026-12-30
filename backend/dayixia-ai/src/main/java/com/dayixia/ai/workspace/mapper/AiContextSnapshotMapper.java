package com.dayixia.ai.workspace.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dayixia.ai.workspace.entity.AiContextSnapshot;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 上下文快照数据访问。
 */
public interface AiContextSnapshotMapper extends BaseMapper<AiContextSnapshot> {

    /**
     * 查询会话最新版本快照。
     *
     * @param sessionId 会话 ID
     * @return 最新快照；不存在返回 null
     */
    @Select("SELECT * FROM ai_context_snapshot WHERE session_id = #{sessionId} AND is_deleted = 0 "
            + "ORDER BY version_no DESC LIMIT 1")
    AiContextSnapshot selectLatestBySessionId(@Param("sessionId") Long sessionId);
}
