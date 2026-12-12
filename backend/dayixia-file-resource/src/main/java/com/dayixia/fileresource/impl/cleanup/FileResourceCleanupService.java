package com.dayixia.fileresource.impl.cleanup;

import com.dayixia.fileresource.api.ResourceCleanupRunner;
import com.dayixia.fileresource.api.enums.CleanupStatus;
import com.dayixia.fileresource.api.model.ResourceRef;
import com.dayixia.fileresource.config.FileResourceProperties;
import com.dayixia.fileresource.entity.FileResourceCleanup;
import com.dayixia.fileresource.impl.storage.LocalResourceStore;
import com.dayixia.fileresource.mapper.FileResourceCleanupMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class FileResourceCleanupService implements ResourceCleanupRunner {

    private final FileResourceCleanupMapper cleanupMapper;
    private final LocalResourceStore resourceStore;
    private final FileResourceProperties properties;
    private final TransactionTemplate transactionTemplate;

    @Override
    public synchronized int cleanOneRound() {
        if (!properties.cleanup().enabled()) {
            return 0;
        }
        List<FileResourceCleanup> due = cleanupMapper.selectDue(LocalDateTime.now(), properties.cleanup().batchSize());
        int completed = 0;
        for (FileResourceCleanup task : due) {
            try {
                resourceStore.delete(ResourceRef.fromString(task.getResourceRef()));
                markDone(task);
                completed++;
            } catch (RuntimeException e) {
                markRetry(task, e);
            }
        }
        return completed;
    }

    private void markDone(FileResourceCleanup task) {
        transactionTemplate.executeWithoutResult(status -> {
            task.setStatus(CleanupStatus.DONE);
            task.setLastError("");
            task.setUpdateTime(LocalDateTime.now());
            cleanupMapper.updateById(task);
        });
    }

    private void markRetry(FileResourceCleanup task, RuntimeException cause) {
        try {
            transactionTemplate.executeWithoutResult(status -> {
                int attempts = task.getAttempts() == null ? 1 : task.getAttempts() + 1;
                task.setAttempts(attempts);
                task.setStatus(CleanupStatus.RETRY);
                task.setNextAttemptAt(LocalDateTime.now().plus(backoff(attempts)));
                task.setLastError(cause.getClass().getSimpleName());
                task.setUpdateTime(LocalDateTime.now());
                cleanupMapper.updateById(task);
            });
        } catch (RuntimeException updateError) {
            log.error("Failed to update file resource cleanup taskId={}", task.getId(), updateError);
        }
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
