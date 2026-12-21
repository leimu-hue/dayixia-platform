package com.dayixia.fileresource.impl.cleanup;

import com.dayixia.common.claim.ClaimGrant;
import com.dayixia.common.claim.ClaimTokenGranter;
import com.dayixia.common.enums.ClaimDomain;
import com.dayixia.common.tx.TransactionHelper;
import com.dayixia.fileresource.api.ResourceCleanupRunner;
import com.dayixia.fileresource.config.FileResourceProperties;
import com.dayixia.fileresource.entity.FileResource;
import com.dayixia.fileresource.impl.storage.ResourceBackend;
import com.dayixia.fileresource.mapper.FileResourceMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * 按资源行记录的存储类型清理文件，并对失败任务执行退避重试。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FileResourceCleanupService implements ResourceCleanupRunner {

    private final FileResourceMapper resourceMapper;
    private final List<ResourceBackend> resourceBackends;
    private final FileResourceProperties properties;
    private final TransactionHelper transactionHelper;
    private final ClaimTokenGranter claimTokenGranter;

    @Override
    public int cleanOneRound() {
        if (!properties.cleanup().enabled()) {
            return 0;
        }
        // 到期时间列是秒精度：带亚秒的 now 写入 MySQL datetime 会被进位到下一秒，本轮就查不到了
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        resourceMapper.expireWriting(now.minus(properties.writingTimeout()), now);
        List<FileResource> due = resourceMapper.selectDue(now, properties.cleanup().batchSize());
        int completed = 0;
        for (FileResource resource : due) {
            ClaimGrant grant = claimTokenGranter.grant(ClaimDomain.FILE_RESOURCE_CLEANUP);
            int claimed = resourceMapper.claimCleanup(resource.getId(), grant.token(), grant.leaseExpiresAt(),
                    grant.grantedAt());
            if (claimed == 0) {
                continue;
            }
            try {
                backend(resource.getStoreType().code()).delete(resource.getStorageKey());
                markPurged(resource, grant);
                completed++;
            } catch (RuntimeException e) {
                log.warn("File resource cleanup failed resourceId={} storeType={} errorType={}", resource.getId(),
                        resource.getStoreType(), e.getClass().getSimpleName());
                markRetry(resource, grant, e);
            }
        }
        return completed;
    }

    private void markPurged(FileResource resource, ClaimGrant grant) {
        try {
            transactionHelper.executeInTransactionWithoutResult(() -> {
                LocalDateTime updateNow = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
                int updated = resourceMapper.markPurgedByIdAndToken(resource.getId(), grant.token(), updateNow);
                if (updated == 0) {
                    log.debug("Skip mark file resource purged because ownership changed resourceId={}",
                            resource.getId());
                }
            });
        } catch (RuntimeException updateError) {
            log.error("Failed to persist file resource cleanup success resourceId={}", resource.getId(),
                    updateError);
        }
    }

    private void markRetry(FileResource resource, ClaimGrant grant, RuntimeException cause) {
        try {
            transactionHelper.executeInTransactionWithoutResult(() -> {
                int attempts = resource.getAttempts() == null ? 1 : resource.getAttempts() + 1;
                LocalDateTime updateNow = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
                int updated = resourceMapper.markRetryByIdAndToken(resource.getId(), grant.token(), attempts,
                        updateNow.plus(backoff(attempts)), cause.getClass().getSimpleName(), updateNow);
                if (updated == 0) {
                    log.debug("Skip mark file resource retry because ownership changed resourceId={}",
                            resource.getId());
                }
            });
        } catch (RuntimeException updateError) {
            log.error("Failed to update file resource cleanup state resourceId={}", resource.getId(), updateError);
        }
    }

    private ResourceBackend backend(String type) {
        for (ResourceBackend backend : resourceBackends) {
            if (backend.type().equals(type)) {
                return backend;
            }
        }
        throw new IllegalStateException("File resource backend is not configured");
    }

    private Duration backoff(int attempts) {
        Duration initial = properties.cleanup().initialBackoff();
        Duration maximum = properties.cleanup().maxBackoff();
        Duration delay = initial;
        for (int i = 1; i < attempts && delay.compareTo(maximum) < 0; i++) {
            try {
                delay = delay.multipliedBy(2);
            } catch (ArithmeticException e) {
                return maximum;
            }
        }
        return delay.compareTo(maximum) > 0 ? maximum : delay;
    }
}
