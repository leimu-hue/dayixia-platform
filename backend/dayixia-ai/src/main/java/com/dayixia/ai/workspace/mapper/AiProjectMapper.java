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

    String RAW_COLUMNS = "id, workspace_id, channel_account_id, name, description, init_source, init_status, "
            + "init_source_url, "
            + "init_error_code, init_error_detail, init_attempts, init_claim_token, init_claim_expires_at, "
            + "data_purge_status, data_purge_attempts, data_purge_next_at, data_purge_error, "
            + "data_purge_claim_token, data_purge_claim_expires_at, create_time, update_time, "
            + "create_user_id, update_user_id, is_deleted";

    /**
     * 按 ID 查询原始记录，包含已逻辑删除行，供幂等删除与后台任务判断。
     *
     * @param id 项目 ID
     * @return 项目原始记录；不存在返回 null
     */
    @Select("SELECT " + RAW_COLUMNS + " FROM ai_project WHERE id = #{id}")
    AiProject selectRawById(@Param("id") Long id);

    /**
     * 查询到期待清理且未被有效领取的已删除项目。
     *
     * @param now   当前时间
     * @param limit 批量上限
     * @return 待清理项目
     */
    @Select("SELECT " + RAW_COLUMNS + " FROM ai_project "
            + "WHERE is_deleted = 1 AND data_purge_status IN ('PENDING', 'FAILED') "
            + "AND data_purge_next_at <= #{now} "
            + "AND (data_purge_claim_token = '' OR data_purge_claim_expires_at <= #{now}) "
            + "ORDER BY data_purge_next_at, id LIMIT #{limit}")
    List<AiProject> selectDueForPurge(@Param("now") LocalDateTime now, @Param("limit") int limit);

    /**
     * 查询可领取中断导入：导入中且无有效领取或租约已到期。
     *
     * @param now 当前交给恢复扫描的秒级时间
     * @return 可领取项目
     */
    @Select("SELECT " + RAW_COLUMNS + " FROM ai_project "
            + "WHERE is_deleted = 0 AND init_status = 'IMPORTING' "
            + "AND (init_claim_token = '' OR init_claim_expires_at <= #{now}) "
            + "ORDER BY init_claim_expires_at, id")
    List<AiProject> selectRecoverableImports(@Param("now") LocalDateTime now);

    // 后台任务无登录态，固定记系统操作人 0，刻意不走自动填充
    @Update("UPDATE ai_project SET init_claim_token = #{token}, init_claim_expires_at = #{expiresAt}, "
            + "update_time = #{now}, update_user_id = 0 "
            + "WHERE id = #{id} AND is_deleted = 0 AND init_status = 'IMPORTING' "
            + "AND (init_claim_token = '' OR init_claim_expires_at <= #{now})")
    int claimImport(@Param("id") Long id, @Param("token") String token,
                    @Param("expiresAt") LocalDateTime expiresAt, @Param("now") LocalDateTime now);

    /**
     * 后台导入成功：仅当前持有者可将导入中项目置 READY 并清空错误与领取凭证；操作人固定记 0。
     *
     * @param id    项目 ID
     * @param token 本次持有者凭证
     * @param now   当前时间
     * @return 受影响行数
     */
    @Update("UPDATE ai_project SET init_status = 'READY', init_error_code = 0, init_error_detail = '', "
            + "init_claim_token = '', init_claim_expires_at = #{now}, "
            + "update_time = #{now}, update_user_id = 0 "
            + "WHERE id = #{id} AND is_deleted = 0 AND init_status = 'IMPORTING' "
            + "AND init_claim_token = #{token}")
    int markImportReady(@Param("id") Long id, @Param("token") String token, @Param("now") LocalDateTime now);

    /**
     * 后台导入失败：仅当前持有者可置 FAILED、记录错误摘要并递增尝试次数；操作人固定记 0。
     *
     * @param id          项目 ID
     * @param token       本次持有者凭证
     * @param errorCode   错误码
     * @param errorDetail 脱敏错误摘要
     * @param now         当前时间
     * @return 受影响行数
     */
    @Update("UPDATE ai_project SET init_status = 'FAILED', init_error_code = #{errorCode}, "
            + "init_error_detail = #{errorDetail}, init_attempts = init_attempts + 1, "
            + "init_claim_token = '', init_claim_expires_at = #{now}, "
            + "update_time = #{now}, update_user_id = 0 "
            + "WHERE id = #{id} AND is_deleted = 0 AND init_status = 'IMPORTING' "
            + "AND init_claim_token = #{token}")
    int markImportFailed(@Param("id") Long id, @Param("token") String token,
                         @Param("errorCode") int errorCode,
                         @Param("errorDetail") String errorDetail, @Param("now") LocalDateTime now);

    @Update("UPDATE ai_project SET data_purge_claim_token = #{token}, "
            + "data_purge_claim_expires_at = #{expiresAt}, update_time = #{now}, update_user_id = 0 "
            + "WHERE id = #{id} AND is_deleted = 1 AND data_purge_status IN ('PENDING', 'FAILED') "
            + "AND data_purge_next_at <= #{now} "
            + "AND (data_purge_claim_token = '' OR data_purge_claim_expires_at <= #{now})")
    int claimPurge(@Param("id") Long id, @Param("token") String token,
                   @Param("expiresAt") LocalDateTime expiresAt, @Param("now") LocalDateTime now);

    /**
     * 后台目录清理成功：仅当前持有者可置 DONE 并清空错误与领取凭证；操作人固定记 0。
     *
     * @param id    项目 ID
     * @param token 本次持有者凭证
     * @param now   当前时间
     * @return 受影响行数
     */
    @Update("UPDATE ai_project SET data_purge_status = 'DONE', data_purge_error = '', "
            + "data_purge_claim_token = '', data_purge_claim_expires_at = #{now}, "
            + "update_time = #{now}, update_user_id = 0 "
            + "WHERE id = #{id} AND is_deleted = 1 AND data_purge_status IN ('PENDING', 'FAILED') "
            + "AND data_purge_claim_token = #{token}")
    int markPurgeDone(@Param("id") Long id, @Param("token") String token, @Param("now") LocalDateTime now);

    /**
     * 后台目录清理失败：仅当前持有者可置 FAILED、递增尝试次数并按退避写入下次时间；操作人固定记 0。
     *
     * @param id          项目 ID
     * @param token       本次持有者凭证
     * @param attempts    累计尝试次数
     * @param nextAt      下次清理时间
     * @param errorDetail 脱敏错误摘要
     * @param now         当前时间
     * @return 受影响行数
     */
    @Update("UPDATE ai_project SET data_purge_status = 'FAILED', data_purge_attempts = #{attempts}, "
            + "data_purge_next_at = #{nextAt}, data_purge_error = #{errorDetail}, "
            + "data_purge_claim_token = '', data_purge_claim_expires_at = #{now}, "
            + "update_time = #{now}, update_user_id = 0 "
            + "WHERE id = #{id} AND is_deleted = 1 AND data_purge_status IN ('PENDING', 'FAILED') "
            + "AND data_purge_claim_token = #{token}")
    int markPurgeFailed(@Param("id") Long id, @Param("token") String token,
                        @Param("attempts") int attempts, @Param("nextAt") LocalDateTime nextAt,
                        @Param("errorDetail") String errorDetail, @Param("now") LocalDateTime now);
}
