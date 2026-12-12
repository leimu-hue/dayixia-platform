package com.dayixia.fileresource.impl.cleanup;

import com.dayixia.fileresource.api.model.ResourceRef;
import com.dayixia.fileresource.config.FileResourceProperties;
import com.dayixia.fileresource.api.enums.CleanupStatus;
import com.dayixia.fileresource.entity.FileResourceCleanup;
import com.dayixia.fileresource.impl.storage.LocalResourceStore;
import com.dayixia.fileresource.mapper.FileResourceCleanupMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FileResourceCleanupServiceTest {

    @Mock
    private FileResourceCleanupMapper mapper;
    @Mock
    private LocalResourceStore resourceStore;
    @Mock
    private TransactionTemplate transactionTemplate;

    @Test
    void cleanOneRound_successfulDeletion_marksTaskDoneAndRetainsAuditRow() {
        FileResourceCleanup task = task();
        when(mapper.selectDue(any(), eq(10))).thenReturn(List.of(task));
        org.mockito.Mockito.doAnswer(invocation -> {
            ((java.util.function.Consumer<org.springframework.transaction.TransactionStatus>) invocation
                    .getArgument(0)).accept(org.mockito.Mockito.mock(org.springframework.transaction.TransactionStatus.class));
            return null;
        }).when(transactionTemplate).executeWithoutResult(any());
        FileResourceCleanupService service = service(true);

        int completed = service.cleanOneRound();

        assertThat(completed).isEqualTo(1);
        verify(resourceStore).delete(new ResourceRef(task.getResourceRef()));
        assertThat(task.getStatus()).isEqualTo(CleanupStatus.DONE);
        verify(mapper).updateById(task);
    }

    @Test
    void cleanOneRound_deleteFailure_schedulesRetryWithoutExposingExceptionMessage() {
        FileResourceCleanup task = task();
        when(mapper.selectDue(any(), eq(10))).thenReturn(List.of(task));
        doThrow(new IllegalStateException("sensitive path")).when(resourceStore)
                .delete(new ResourceRef(task.getResourceRef()));
        org.mockito.Mockito.doAnswer(invocation -> {
            ((java.util.function.Consumer<org.springframework.transaction.TransactionStatus>) invocation
                    .getArgument(0)).accept(org.mockito.Mockito.mock(org.springframework.transaction.TransactionStatus.class));
            return null;
        }).when(transactionTemplate).executeWithoutResult(any());
        FileResourceCleanupService service = service(true);

        int completed = service.cleanOneRound();

        assertThat(completed).isZero();
        assertThat(task.getStatus()).isEqualTo(CleanupStatus.RETRY);
        assertThat(task.getAttempts()).isEqualTo(1);
        assertThat(task.getLastError()).isEqualTo("IllegalStateException");
        assertThat(task.getNextAttemptAt()).isAfter(LocalDateTime.now());
        verify(mapper).updateById(task);
    }

    @Test
    void cleanOneRound_disabled_doesNotQueryQueue() {
        assertThat(service(false).cleanOneRound()).isZero();
        verify(mapper, never()).selectDue(any(), any(Integer.class));
    }

    private FileResourceCleanupService service(boolean enabled) {
        var props = new FileResourceProperties("LOCAL", new FileResourceProperties.Local("./target/test-resource"),
                new FileResourceProperties.Cleanup(enabled, 10, null, null));
        return new FileResourceCleanupService(mapper, resourceStore, props, transactionTemplate);
    }

    private FileResourceCleanup task() {
        FileResourceCleanup task = new FileResourceCleanup();
        task.setId(1L);
        task.setResourceRef("a".repeat(32));
        task.setStoreType("LOCAL");
        task.setStatus(CleanupStatus.PENDING);
        task.setAttempts(0);
        task.setNextAttemptAt(LocalDateTime.now().minusMinutes(1));
        return task;
    }
}
