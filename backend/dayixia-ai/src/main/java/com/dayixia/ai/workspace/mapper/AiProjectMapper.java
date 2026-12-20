package com.dayixia.ai.workspace.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dayixia.ai.workspace.entity.AiProject;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 项目数据访问。
 */
public interface AiProjectMapper extends BaseMapper<AiProject> {

    String RAW_COLUMNS = "id, workspace_id, name, description, init_source, init_status, init_source_url, "
            + "init_error_code, init_error_detail, init_attempts, data_purge_status, data_purge_attempts, "
            + "data_purge_next_at, data_purge_error, create_time, update_time, create_user_id, update_user_id, "
            + "is_deleted";

    /**
     * 按 ID 查询原始记录，包含已逻辑删除行，供幂等删除与后台任务判断。
     *
     * @param id 项目 ID
     * @return 项目原始记录；不存在返回 null
     */
    @Select("SELECT " + RAW_COLUMNS + " FROM ai_project WHERE id = #{id}")
    AiProject selectRawById(@Param("id") Long id);

    /**
     * 查询到期待清理的已删除项目。
     *
     * @param now   当前时间
     * @param limit 批量上限
     * @return 待清理项目
     */
    @Select("SELECT " + RAW_COLUMNS + " FROM ai_project "
            + "WHERE is_deleted = 1 AND data_purge_status IN ('PENDING', 'FAILED') "
            + "AND data_purge_next_at <= #{now} ORDER BY data_purge_next_at, id LIMIT #{limit}")
    List<AiProject> selectDueForPurge(@Param("now") LocalDateTime now, @Param("limit") int limit);

    /**
     * 后台导入成功：置 READY 并清空错误；操作人固定记 0。
     *
     * @param id  项目 ID
     * @param now 当前时间
     * @return 受影响行数
     */
    @Update("UPDATE ai_project SET init_status = 'READY', init_error_code = 0, init_error_detail = '', "
            + "update_time = #{now}, update_user_id = 0 "
            + "WHERE id = #{id} AND is_deleted = 0 AND init_status = 'IMPORTING'")
    int markImportReady(@Param("id") Long id, @Param("now") LocalDateTime now);

    /**
     * 后台导入失败：置 FAILED、记录错误摘要并递增尝试次数；操作人固定记 0。
     *
     * @param id          项目 ID
     * @param errorCode   错误码
     * @param errorDetail 脱敏错误摘要
     * @param now         当前时间
     * @return 受影响行数
     */
    @Update("UPDATE ai_project SET init_status = 'FAILED', init_error_code = #{errorCode}, "
            + "init_error_detail = #{errorDetail}, init_attempts = init_attempts + 1, "
            + "update_time = #{now}, update_user_id = 0 "
            + "WHERE id = #{id} AND is_deleted = 0 AND init_status = 'IMPORTING'")
    int markImportFailed(@Param("id") Long id, @Param("errorCode") int errorCode,
                         @Param("errorDetail") String errorDetail, @Param("now") LocalDateTime now);

    /**
     * 后台目录清理成功：置 DONE 并清空错误，保留下次清理时间非空值；操作人固定记 0。
     *
     * @param id  项目 ID
     * @param now 当前时间
     * @return 受影响行数
     */
    @Update("UPDATE ai_project SET data_purge_status = 'DONE', data_purge_error = '', "
            + "update_time = #{now}, update_user_id = 0 "
            + "WHERE id = #{id} AND is_deleted = 1")
    int markPurgeDone(@Param("id") Long id, @Param("now") LocalDateTime now);

    /**
     * 后台目录清理失败：置 FAILED、递增尝试次数并按退避写入下次时间；操作人固定记 0。
     *
     * @param id          项目 ID
     * @param attempts    累计尝试次数
     * @param nextAt      下次清理时间
     * @param errorDetail 脱敏错误摘要
     * @param now         当前时间
     * @return 受影响行数
     */
    @Update("UPDATE ai_project SET data_purge_status = 'FAILED', data_purge_attempts = #{attempts}, "
            + "data_purge_next_at = #{nextAt}, data_purge_error = #{errorDetail}, "
            + "update_time = #{now}, update_user_id = 0 "
            + "WHERE id = #{id} AND is_deleted = 1")
    int markPurgeFailed(@Param("id") Long id, @Param("attempts") int attempts,
                        @Param("nextAt") LocalDateTime nextAt, @Param("errorDetail") String errorDetail,
                        @Param("now") LocalDateTime now);
}
