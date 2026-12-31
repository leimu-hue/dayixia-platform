package com.dayixia.fileresource.mapper;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dayixia.fileresource.api.enums.CleanupReason;
import com.dayixia.fileresource.api.enums.ResourceStatus;
import com.dayixia.fileresource.entity.FileResource;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 文件资源登记表查询与状态更新。
 */
public interface FileResourceMapper extends BaseMapper<FileResource> {

    @Select("""
            SELECT id, relative_path, store_type, storage_key, content_type, size_bytes, status, reason,
                   attempts, next_attempt_at, last_error, cleanup_claim_token, cleanup_claim_expires_at,
                   create_time, update_time, create_user_id, update_user_id, is_deleted
            FROM file_resource
            WHERE id = #{id} AND status = 'ACTIVE' AND is_deleted = 0
            """)
    FileResource selectActive(@Param("id") Long id);

    @Select("""
            SELECT id, relative_path, store_type, storage_key, content_type, size_bytes, status, reason,
                   attempts, next_attempt_at, last_error, cleanup_claim_token, cleanup_claim_expires_at,
                   create_time, update_time, create_user_id, update_user_id, is_deleted
            FROM file_resource
            WHERE status = 'PENDING_DELETE' AND next_attempt_at <= #{now} AND is_deleted = 0
              AND (cleanup_claim_token = '' OR cleanup_claim_expires_at <= #{now})
            ORDER BY next_attempt_at, id
            LIMIT #{limit}
            """)
    List<FileResource> selectDue(@Param("now") LocalDateTime now, @Param("limit") int limit);

    @Select("""
            SELECT COALESCE(SUM(size_bytes), 0)
            FROM file_resource
            WHERE relative_path = #{relativePath}
              AND status IN ('WRITING', 'ACTIVE', 'PENDING_DELETE')
              AND is_deleted = 0
            """)
    long sumSizeByRelativePath(@Param("relativePath") String relativePath);

    default int markActive(Long id, long sizeBytes) {
        FileResource patch = new FileResource();
        patch.setStatus(ResourceStatus.ACTIVE);
        patch.setSizeBytes(sizeBytes);
        return update(patch, new LambdaUpdateWrapper<FileResource>()
                .eq(FileResource::getId, id)
                .eq(FileResource::getStatus, ResourceStatus.WRITING)
                .eq(FileResource::getDeleted, 0));
    }

    default int markDeleted(Long id, CleanupReason reason, LocalDateTime now) {
        FileResource patch = new FileResource();
        patch.setStatus(ResourceStatus.PENDING_DELETE);
        patch.setReason(reason);
        patch.setNextAttemptAt(now);
        patch.setCleanupClaimToken("");
        patch.setCleanupClaimExpiresAt(now);
        return update(patch, new LambdaUpdateWrapper<FileResource>()
                .eq(FileResource::getId, id)
                .in(FileResource::getStatus, ResourceStatus.ACTIVE, ResourceStatus.WRITING)
                .eq(FileResource::getDeleted, 0));
    }

    // 清理任务无登录态，固定记系统操作人 0，刻意不走自动填充
    @Update("""
            UPDATE file_resource
            SET cleanup_claim_token = #{token}, cleanup_claim_expires_at = #{expiresAt},
                update_time = #{now}, update_user_id = 0
            WHERE id = #{id} AND status = 'PENDING_DELETE' AND next_attempt_at <= #{now} AND is_deleted = 0
              AND (cleanup_claim_token = '' OR cleanup_claim_expires_at <= #{now})
            """)
    int claimCleanup(@Param("id") Long id, @Param("token") String token,
                     @Param("expiresAt") LocalDateTime expiresAt, @Param("now") LocalDateTime now);

    // 清理任务无登录态，固定记系统操作人 0，刻意不走自动填充
    @Update("""
            UPDATE file_resource
            SET status = 'PURGED', last_error = '', cleanup_claim_token = '',
                cleanup_claim_expires_at = #{now}, update_time = #{now}, update_user_id = 0
            WHERE id = #{id} AND status = 'PENDING_DELETE' AND is_deleted = 0
              AND cleanup_claim_token = #{token}
            """)
    int markPurgedByIdAndToken(@Param("id") Long id, @Param("token") String token,
                               @Param("now") LocalDateTime now);

    // 清理任务无登录态，固定记系统操作人 0，刻意不走自动填充
    @Update("""
            UPDATE file_resource
            SET attempts = #{attempts}, next_attempt_at = #{nextAttemptAt}, last_error = #{lastError},
                cleanup_claim_token = '', cleanup_claim_expires_at = #{now},
                update_time = #{now}, update_user_id = 0
            WHERE id = #{id} AND status = 'PENDING_DELETE' AND is_deleted = 0
              AND cleanup_claim_token = #{token}
            """)
    int markRetryByIdAndToken(@Param("id") Long id, @Param("token") String token,
                              @Param("attempts") int attempts,
                              @Param("nextAttemptAt") LocalDateTime nextAttemptAt,
                              @Param("lastError") String lastError,
                              @Param("now") LocalDateTime now);

    // 清理任务无登录态，固定记系统操作人 0，刻意不走自动填充
    @Update("""
            UPDATE file_resource
            SET status = 'PENDING_DELETE', reason = 'COMPENSATION', next_attempt_at = #{now},
                cleanup_claim_token = '', cleanup_claim_expires_at = #{now},
                update_time = #{now}, update_user_id = 0
            WHERE status = 'WRITING' AND create_time <= #{before} AND is_deleted = 0
            """)
    int expireWriting(@Param("before") LocalDateTime before, @Param("now") LocalDateTime now);
}
