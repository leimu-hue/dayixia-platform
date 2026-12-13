package com.dayixia.fileresource.impl.cleanup;

import com.dayixia.fileresource.api.enums.ResourceStatus;
import com.dayixia.fileresource.api.enums.StoreType;
import com.dayixia.fileresource.config.FileResourceProperties;
import com.dayixia.fileresource.entity.FileResource;
import com.dayixia.fileresource.impl.storage.ResourceBackend;
import com.dayixia.fileresource.mapper.FileResourceMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FileResourceCleanupServiceTest {

    @Mock
    private FileResourceMapper resourceMapper;
    @Mock
    private ResourceBackend resourceBackend;
    @Mock
    private TransactionTemplate transactionTemplate;

    @Test
    void cleanOneRound_successfulDeletion_marksResourcePurged() {
        FileResource resource = dueResource();
        ArgumentCaptor<LocalDateTime> now = ArgumentCaptor.forClass(LocalDateTime.class);
        when(resourceMapper.selectDue(now.capture(), eq(10))).thenReturn(List.of(resource));
        executeTransactions();
        FileResourceCleanupService service = service(true);

        int completed = service.cleanOneRound();

        assertThat(completed).isEqualTo(1);
        // 到期时间列是秒精度：带亚秒的 now 写入 MySQL datetime 会被进位到下一秒，当轮就查不到自己刚标记的行
        assertThat(now.getValue().getNano()).isZero();
        verify(resourceBackend).delete("skill/version/2026/12/13/7");
        verify(resourceMapper).expireWriting(any(), any());
        verify(resourceMapper).markPurged(eq(7L), any());
    }

    @Test
    void cleanOneRound_deleteFailure_schedulesRetryWithoutStoringMessage() {
        FileResource resource = dueResource();
        when(resourceMapper.selectDue(any(), eq(10))).thenReturn(List.of(resource));
        doThrow(new IllegalStateException("private storage path")).when(resourceBackend)
                .delete(resource.getStorageKey());
        executeTransactions();
        FileResourceCleanupService service = service(true);

        assertThat(service.cleanOneRound()).isZero();

        verify(resourceMapper).markRetry(eq(7L), eq(1), any(LocalDateTime.class),
                eq("IllegalStateException"), any(LocalDateTime.class));
    }

    @Test
    void cleanOneRound_disabled_doesNotTouchResources() {
        assertThat(service(false).cleanOneRound()).isZero();

        verify(resourceMapper, never()).selectDue(any(), any(Integer.class));
        verify(resourceMapper, never()).expireWriting(any(), any());
    }

    private void executeTransactions() {
        doAnswer(invocation -> {
            ((Consumer<TransactionStatus>) invocation.getArgument(0))
                    .accept(org.mockito.Mockito.mock(TransactionStatus.class));
            return null;
        }).when(transactionTemplate).executeWithoutResult(any());
        when(resourceBackend.type()).thenReturn(StoreType.LOCAL.code());
    }

    private FileResourceCleanupService service(boolean enabled) {
        var properties = new FileResourceProperties("LOCAL", new FileResourceProperties.Local("./target/test-resource"),
                new FileResourceProperties.Cleanup(enabled, 10, Duration.ofMinutes(1), Duration.ofHours(6)),
                Duration.ofMinutes(10));
        return new FileResourceCleanupService(resourceMapper, List.of(resourceBackend), properties,
                transactionTemplate);
    }

    private FileResource dueResource() {
        FileResource resource = new FileResource();
        resource.setId(7L);
        resource.setStoreType(StoreType.LOCAL);
        resource.setStorageKey("skill/version/2026/12/13/7");
        resource.setStatus(ResourceStatus.PENDING_DELETE);
        resource.setAttempts(0);
        resource.setNextAttemptAt(LocalDateTime.now().minusMinutes(1));
        return resource;
    }
}
