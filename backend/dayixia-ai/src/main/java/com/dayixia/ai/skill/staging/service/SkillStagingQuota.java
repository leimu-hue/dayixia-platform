package com.dayixia.ai.skill.staging.service;

import com.dayixia.ai.skill.config.SkillStagingProperties;
import com.dayixia.ai.skill.config.SkillStorageProperties;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.fileresource.api.ResourceStore;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * 暂存包容量预留；已登记资源的实际占用由资源表聚合统计。
 */
@Component
@RequiredArgsConstructor
public class SkillStagingQuota {

    private final SkillStagingProperties stagingProperties;
    private final SkillStorageProperties storageProperties;
    private final ResourceStore resourceStore;
    private final Map<String, Long> reservations = new HashMap<>();

    public synchronized void reserve(String batchId, long bytes) {
        long maxTotalBytes = stagingProperties.maxTotalBytes().toBytes();
        if (batchId == null || batchId.isBlank() || bytes <= 0 || bytes > stagingProperties.maxBatchBytes().toBytes()
                || bytes > maxTotalBytes
                || reservations.containsKey(batchId)) {
            throw new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED);
        }
        long committed = resourceStore.sumSize(storageProperties.stagingLocation());
        if (committed > maxTotalBytes) {
            throw new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED);
        }
        long utilized = committed;
        for (long reserved : reservations.values()) {
            if (reserved > maxTotalBytes - utilized) {
                throw new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED);
            }
            utilized += reserved;
        }
        if (bytes > maxTotalBytes - utilized) {
            throw new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED);
        }
        reservations.put(batchId, bytes);
    }

    public synchronized void release(String batchId) {
        reservations.remove(batchId);
    }

    public long utilizedBytes() {
        return resourceStore.sumSize(storageProperties.stagingLocation());
    }

    public long maxBatchBytes() {
        return stagingProperties.maxBatchBytes().toBytes();
    }
}
