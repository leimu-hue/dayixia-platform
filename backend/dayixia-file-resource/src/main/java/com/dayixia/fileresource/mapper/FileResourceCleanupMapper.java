package com.dayixia.fileresource.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dayixia.fileresource.entity.FileResourceCleanup;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

public interface FileResourceCleanupMapper extends BaseMapper<FileResourceCleanup> {

    @Select("""
            SELECT *
            FROM file_resource_cleanup
            WHERE status IN ('PENDING', 'RETRY')
              AND next_attempt_at <= #{now}
              AND is_deleted = 0
            ORDER BY next_attempt_at, id
            LIMIT #{limit}
            """)
    List<FileResourceCleanup> selectDue(LocalDateTime now, int limit);
}
