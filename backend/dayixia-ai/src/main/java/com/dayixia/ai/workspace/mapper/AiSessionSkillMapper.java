package com.dayixia.ai.workspace.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dayixia.ai.workspace.entity.AiSessionSkill;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

/**
 * 会话技能冻结数据访问。
 */
public interface AiSessionSkillMapper extends BaseMapper<AiSessionSkill> {

    /**
     * 条件失效：仅 ACTIVE 冻结可更新，更新成功方负责发布失效事件；操作人固定记 0。
     *
     * @param id     冻结行 ID
     * @param status 目标状态代码
     * @param reason 失效原因代码
     * @param now    当前时间
     * @return 受影响行数
     */
    @Update("UPDATE ai_session_skill SET status = #{status}, invalid_reason = #{reason}, "
            + "invalidated_time = #{now}, update_time = #{now}, update_user_id = 0 "
            + "WHERE id = #{id} AND status = 'ACTIVE' AND is_deleted = 0")
    int invalidateIfActive(@Param("id") Long id, @Param("status") String status,
                           @Param("reason") String reason, @Param("now") LocalDateTime now);

    /**
     * 重新冻结或刷新有效冻结：更新版本、状态、原因、描述快照与时间；操作人固定记 0。
     *
     * @param id                  冻结行 ID
     * @param versionId           冻结版本 ID
     * @param status              目标状态代码
     * @param reason              失效原因代码
     * @param descriptionSnapshot 描述快照
     * @param invalidatedTime     失效时间
     * @param now                 当前时间
     * @return 受影响行数
     */
    @Update("UPDATE ai_session_skill SET version_id = #{versionId}, status = #{status}, "
            + "invalid_reason = #{reason}, description_snapshot = #{descriptionSnapshot}, "
            + "invalidated_time = #{invalidatedTime}, update_time = #{now}, update_user_id = 0 "
            + "WHERE id = #{id} AND is_deleted = 0")
    int refreshFreeze(@Param("id") Long id, @Param("versionId") Long versionId,
                      @Param("status") String status, @Param("reason") String reason,
                      @Param("descriptionSnapshot") String descriptionSnapshot,
                      @Param("invalidatedTime") LocalDateTime invalidatedTime,
                      @Param("now") LocalDateTime now);
}
