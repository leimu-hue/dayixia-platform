package com.dayixia.fileresource.impl.cleanup;

import com.dayixia.common.claim.ClaimGrant;
import com.dayixia.common.claim.ClaimTokenGranter;
import com.dayixia.common.enums.ClaimDomain;
import com.dayixia.common.tx.TransactionHelper;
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

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FileResourceCleanupServiceTest {

    private static final String TOKEN = "00000000-0000-0000-0000-000000000007";

    @Mock
    private FileResourceMapper resourceMapper;
    @Mock
    private ResourceBackend resourceBackend;
    @Mock
    private TransactionHelper transactionHelper;
    @Mock
    private ClaimTokenGranter claimTokenGranter;

    @Test
    void cleanOneRound_successfulDeletion_claimsThenMarksResourcePurgedByToken() {
        FileResource resource = dueResource();
        LocalDateTime grantedAt = LocalDateTime.of(2026, 12, 21, 10, 0, 0);
        ClaimGrant grant = new ClaimGrant(TOKEN, grantedAt, grantedAt.plusMinutes(10));
        ArgumentCaptor<LocalDateTime> queryNow = ArgumentCaptor.forClass(LocalDateTime.class);
        when(resourceMapper.selectDue(queryNow.capture(), eq(10))).thenReturn(List.of(resource));
        when(claimTokenGranter.grant(ClaimDomain.FILE_RESOURCE_CLEANUP)).thenReturn(grant);
        when(resourceMapper.claimCleanup(resource.getId(), TOKEN, grantedAt.plusMinutes(10), grantedAt))
                .thenReturn(1);
        executeTransactions();
        FileResourceCleanupService service = service(true);

        int completed = service.cleanOneRound();

        assertThat(completed).isEqualTo(1);
        // 到期时间列是秒精度：带亚秒的 now 写入 MySQL datetime 会被进位到下一秒，当轮就查不到自己刚标记的行
        assertThat(queryNow.getValue().getNano()).isZero();
        verify(claimTokenGranter).grant(ClaimDomain.FILE_RESOURCE_CLEANUP);
        verify(resourceMapper).claimCleanup(resource.getId(), TOKEN, grantedAt.plusMinutes(10), grantedAt);
        verify(resourceBackend).delete("skill/version/2026/12/13/7");
        verify(resourceMapper).expireWriting(any(), any());
        verify(resourceMapper).markPurgedByIdAndToken(eq(7L), eq(TOKEN), any(LocalDateTime.class));
    }

    @Test
    void cleanOneRound_claimLost_skipsDeletionAndWriteBack() {
        FileResource resource = dueResource();
        LocalDateTime grantedAt = LocalDateTime.of(2026, 12, 21, 10, 0, 0);
        ClaimGrant grant = new ClaimGrant(TOKEN, grantedAt, grantedAt.plusMinutes(10));
        when(resourceMapper.selectDue(any(), eq(10))).thenReturn(List.of(resource));
        when(claimTokenGranter.grant(ClaimDomain.FILE_RESOURCE_CLEANUP)).thenReturn(grant);
        when(resourceMapper.claimCleanup(resource.getId(), TOKEN, grantedAt.plusMinutes(10), grantedAt))
                .thenReturn(0);
        FileResourceCleanupService service = service(true);

        assertThat(service.cleanOneRound()).isZero();

        verify(resourceBackend, never()).delete(any());
        verify(resourceMapper, never()).markPurgedByIdAndToken(any(), any(), any());
        verify(resourceMapper, never()).markRetryByIdAndToken(any(), any(), anyInt(), any(), any(), any());
    }

    @Test
    void cleanOneRound_deleteFailure_schedulesRetryWithoutStoringMessage() {
        FileResource resource = dueResource();
        LocalDateTime grantedAt = LocalDateTime.of(2026, 12, 21, 10, 0, 0);
        ClaimGrant grant = new ClaimGrant(TOKEN, grantedAt, grantedAt.plusMinutes(10));
        when(resourceMapper.selectDue(any(), eq(10))).thenReturn(List.of(resource));
        when(claimTokenGranter.grant(ClaimDomain.FILE_RESOURCE_CLEANUP)).thenReturn(grant);
        when(resourceMapper.claimCleanup(resource.getId(), TOKEN, grantedAt.plusMinutes(10), grantedAt))
                .thenReturn(1);
        doThrow(new IllegalStateException("private storage path")).when(resourceBackend)
                .delete(resource.getStorageKey());
        executeTransactions();
        FileResourceCleanupService service = service(true);

        assertThat(service.cleanOneRound()).isZero();

        verify(resourceMapper).markRetryByIdAndToken(eq(7L), eq(TOKEN), eq(1), any(LocalDateTime.class),
                eq("IllegalStateException"), any(LocalDateTime.class));
    }

    @Test
    void cleanOneRound_oldHolderWriteBackIsIgnoredWithoutThrowing() {
        FileResource resource = dueResource();
        LocalDateTime grantedAt = LocalDateTime.of(2026, 12, 21, 10, 0, 0);
        ClaimGrant grant = new ClaimGrant(TOKEN, grantedAt, grantedAt.plusMinutes(10));
        when(resourceMapper.selectDue(any(), eq(10))).thenReturn(List.of(resource));
        when(claimTokenGranter.grant(ClaimDomain.FILE_RESOURCE_CLEANUP)).thenReturn(grant);
        when(resourceMapper.claimCleanup(resource.getId(), TOKEN, grantedAt.plusMinutes(10), grantedAt))
                .thenReturn(1);
        when(resourceMapper.markPurgedByIdAndToken(eq(7L), eq(TOKEN), any(LocalDateTime.class))).thenReturn(0);
        executeTransactions();
        FileResourceCleanupService service = service(true);

        assertThat(service.cleanOneRound()).isEqualTo(1);

        verify(resourceMapper).markPurgedByIdAndToken(eq(7L), eq(TOKEN), any(LocalDateTime.class));
    }

    @Test
    void cleanOneRound_disabled_doesNotTouchResources() {
        assertThat(service(false).cleanOneRound()).isZero();

        verify(resourceMapper, never()).selectDue(any(), any(Integer.class));
        verify(resourceMapper, never()).expireWriting(any(), any());
        verifyNoInteractions(claimTokenGranter);
    }

    private void executeTransactions() {
        doAnswer(invocation -> {
            ((Runnable) invocation.getArgument(0)).run();
            return null;
        }).when(transactionHelper).executeInTransactionWithoutResult(any(Runnable.class));
        when(resourceBackend.type()).thenReturn(StoreType.LOCAL.code());
    }

    private FileResourceCleanupService service(boolean enabled) {
        var properties = new FileResourceProperties("LOCAL", new FileResourceProperties.Local("./target/test-resource"),
                new FileResourceProperties.Cleanup(enabled, 10, Duration.ofMinutes(1), Duration.ofHours(6)),
                Duration.ofMinutes(10));
        return new FileResourceCleanupService(resourceMapper, List.of(resourceBackend), properties,
                transactionHelper, claimTokenGranter);
    }

    private FileResource dueResource() {
        FileResource resource = new FileResource();
        resource.setId(7L);
        resource.setStoreType(StoreType.LOCAL);
        resource.setStorageKey("skill/version/2026/12/13/7");
        resource.setStatus(ResourceStatus.PENDING_DELETE);
        resource.setAttempts(0);
        resource.setNextAttemptAt(LocalDateTime.now().minusMinutes(1).truncatedTo(ChronoUnit.SECONDS));
        return resource;
    }
}
