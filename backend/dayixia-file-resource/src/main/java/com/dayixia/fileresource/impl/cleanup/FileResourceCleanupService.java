package com.dayixia.fileresource.impl.cleanup;

import com.dayixia.fileresource.api.ResourceCleanupRunner;
import com.dayixia.fileresource.config.FileResourceProperties;
import com.dayixia.fileresource.entity.FileResource;
import com.dayixia.fileresource.impl.storage.ResourceBackend;
import com.dayixia.fileresource.mapper.FileResourceMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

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
    private final TransactionTemplate transactionTemplate;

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
            try {
                backend(resource.getStoreType().code()).delete(resource.getStorageKey());
                markPurged(resource);
                completed++;
            } catch (RuntimeException e) {
                log.warn("File resource cleanup failed resourceId={} storeType={} errorType={}",
                        resource.getId(), resource.getStoreType(), e.getClass().getSimpleName());
                markRetry(resource, e);
            }
        }
        return completed;
    }

    private void markPurged(FileResource resource) {
        transactionTemplate.executeWithoutResult(status ->
                resourceMapper.markPurged(resource.getId(), LocalDateTime.now()));
    }

    private void markRetry(FileResource resource, RuntimeException cause) {
        try {
            transactionTemplate.executeWithoutResult(status -> {
                int attempts = resource.getAttempts() == null ? 1 : resource.getAttempts() + 1;
                LocalDateTime now = LocalDateTime.now();
                resourceMapper.markRetry(resource.getId(), attempts, now.plus(backoff(attempts)),
                        cause.getClass().getSimpleName(), now);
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
