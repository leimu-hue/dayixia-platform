package com.dayixia.fileresource.impl.storage;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.fileresource.api.enums.CleanupReason;
import com.dayixia.fileresource.api.enums.ResourceStatus;
import com.dayixia.fileresource.api.enums.StoreType;
import com.dayixia.fileresource.api.model.ResourceDraft;
import com.dayixia.fileresource.api.model.ResourceLocation;
import com.dayixia.fileresource.api.model.ResourceMetadata;
import com.dayixia.fileresource.config.FileResourceProperties;
import com.dayixia.fileresource.entity.FileResource;
import com.dayixia.fileresource.mapper.FileResourceMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LocalResourceStoreTest {

    @TempDir
    Path tempDir;

    @Mock
    private FileResourceMapper resourceMapper;
    @Mock
    private TransactionTemplate transactionTemplate;

    private FileResourceProperties properties;
    private FileResource resource;
    private LocalResourceStore store;
    private LocalResourceBackend backend;

    @BeforeEach
    void setUp() {
        properties = new FileResourceProperties("LOCAL", new FileResourceProperties.Local(tempDir.toString()),
                new FileResourceProperties.Cleanup(true, 10, null, null), Duration.ofMinutes(10));
        backend = new LocalResourceBackend(properties);
        store = new LocalResourceStore(properties, resourceMapper, List.of(backend), transactionTemplate, () -> 7L);
    }

    private void stubTransactions() {
        doAnswer(invocation -> {
            TransactionCallback<?> callback = invocation.getArgument(0);
            return callback.doInTransaction(new SimpleTransactionStatus());
        }).when(transactionTemplate).execute(any(TransactionCallback.class));
    }

    private void stubRegister() {
        when(resourceMapper.insert(any(FileResource.class))).thenAnswer(invocation -> {
            resource = invocation.getArgument(0);
            resource.setId(17L);
            return 1;
        });
        when(resourceMapper.updateById(any(FileResource.class))).thenAnswer(invocation -> {
            resource = invocation.getArgument(0);
            return 1;
        });
    }

    private void stubLoadedResource() {
        when(resourceMapper.selectById(17L)).thenAnswer(invocation -> resource);
    }

    private void stubWriting() {
        stubRegister();
        stubLoadedResource();
    }

    private void stubMarkDeleted() {
        when(resourceMapper.markDeleted(eq(17L), any(CleanupReason.class), any())).thenAnswer(invocation -> {
            resource.setStatus(ResourceStatus.PENDING_DELETE);
            resource.setReason(invocation.getArgument(1));
            return 1;
        });
    }

    private void stubCommit() {
        when(resourceMapper.markActive(eq(17L), any(Long.class), any())).thenAnswer(invocation -> {
            resource.setStatus(ResourceStatus.ACTIVE);
            resource.setSizeBytes(invocation.getArgument(1));
            return 1;
        });
    }

    @Test
    void save_thenOpenRead_returnsGeneratedIdAndPreservesContent() throws Exception {
        stubTransactions();
        stubWriting();
        stubCommit();
        byte[] expected = {0, 1, 2, (byte) 255};

        Long resourceId = store.save(new ResourceLocation("skill/version"),
                new ByteArrayInputStream(expected), new ResourceMetadata("application/octet-stream", 4L));

        assertThat(resourceId).isEqualTo(17L);
        assertThat(resource.getRelativePath()).isEqualTo("skill/version");
        assertThat(resource.getStoreType()).isEqualTo(StoreType.LOCAL);
        assertThat(resource.getStorageKey()).matches("skill/version/\\d{4}/\\d{2}/\\d{2}/17");
        assertThat(resource.getStatus()).isEqualTo(ResourceStatus.ACTIVE);
        assertThat(resource.getSizeBytes()).isEqualTo(4L);
        verify(transactionTemplate, org.mockito.Mockito.times(2)).execute(any(TransactionCallback.class));
        when(resourceMapper.selectActive(17L)).thenReturn(resource);
        try (var input = store.openRead(17L)) {
            assertThat(input.readAllBytes()).containsExactly(expected);
        }
        assertThat(store.metadata(17L)).isEqualTo(new ResourceMetadata("application/octet-stream", 4L));
        assertThat(resource.getCreateUserId()).isEqualTo(7L);
        assertThat(resource.getUpdateUserId()).isEqualTo(7L);
    }

    @Test
    void isOwnedBy_comparesResourceCreatorAndLocation() {
        stubTransactions();
        stubWriting();
        stubCommit();
        Long resourceId = store.save(new ResourceLocation("user/avatar"),
                new ByteArrayInputStream(new byte[]{1}), new ResourceMetadata("image/png", 1L));
        when(resourceMapper.selectActive(resourceId)).thenReturn(resource);

        assertThat(store.isOwnedBy(resourceId, 7L, new ResourceLocation("user/avatar"))).isTrue();
        assertThat(store.isOwnedBy(resourceId, 8L, new ResourceLocation("user/avatar"))).isFalse();
        assertThatThrownBy(() -> store.isOwnedBy(resourceId, 7L, new ResourceLocation("skill/version")))
                .isInstanceOfSatisfying(BusinessException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.FILE_NOT_FOUND));
    }

    @Test
    void save_lengthMismatch_marksResourceForCleanupAndRemovesPartialFile() throws Exception {
        stubTransactions();
        stubWriting();
        stubMarkDeleted();
        assertThatThrownBy(() -> store.save(new ResourceLocation("skill/version"),
                new ByteArrayInputStream(new byte[]{1, 2}), new ResourceMetadata("", 3L)))
                .isInstanceOf(BusinessException.class);

        assertThat(resource.getStatus()).isEqualTo(ResourceStatus.PENDING_DELETE);
        try (var files = Files.walk(tempDir)) {
            assertThat(files.filter(Files::isRegularFile)).isEmpty();
        }
    }

    @Test
    void delete_activeResource_marksItPendingAndNoLongerReadable() {
        stubTransactions();
        stubWriting();
        stubCommit();
        stubMarkDeleted();
        store.save(new ResourceLocation("user/avatar"), new ByteArrayInputStream(new byte[]{1}),
                new ResourceMetadata("image/png", 1L));

        store.delete(17L, CleanupReason.USER_AVATAR);

        ArgumentCaptor<LocalDateTime> dueAt = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(resourceMapper).markDeleted(eq(17L), eq(CleanupReason.USER_AVATAR), dueAt.capture());
        // 到期时间列是秒精度，写入带亚秒的时间会被 MySQL 进位到下一秒，当轮清理查不到
        assertThat(dueAt.getValue().getNano()).isZero();
        assertThat(resource.getStatus()).isEqualTo(ResourceStatus.PENDING_DELETE);
    }

    @Test
    void begin_pathTraversalLocation_isRejectedBeforeDatabaseAccess() {
        assertThatThrownBy(() -> new ResourceLocation("../outside"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void localBackend_pathTraversalStorageKey_isRejected() {
        assertThatThrownBy(() -> backend.openWrite("../outside"))
                .isInstanceOfSatisfying(BusinessException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
    }

    @Test
    void openRead_nonPositiveId_isReportedAsNotFound() {
        assertThatThrownBy(() -> store.openRead(0L))
                .isInstanceOfSatisfying(BusinessException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.FILE_NOT_FOUND));
    }

    @Test
    void metadata_wrongBusinessLocation_isReportedAsNotFound() {
        stubTransactions();
        stubWriting();
        stubCommit();
        Long resourceId = store.save(new ResourceLocation("skill/version"),
                new ByteArrayInputStream(new byte[]{1}), new ResourceMetadata("application/zip", 1L));
        when(resourceMapper.selectActive(resourceId)).thenReturn(resource);

        assertThatThrownBy(() -> store.metadata(resourceId, new ResourceLocation("user/avatar")))
                .isInstanceOfSatisfying(BusinessException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.FILE_NOT_FOUND));
    }

    @Test
    void begin_openWriteFailure_marksResourcePendingDeleteAndRethrows() {
        stubTransactions();
        stubRegister();
        stubMarkDeleted();
        BusinessException failure = new BusinessException(ErrorCode.SYSTEM_BUSY);
        ResourceBackend failingBackend = mock(ResourceBackend.class);
        when(failingBackend.type()).thenReturn(StoreType.LOCAL.code());
        when(failingBackend.openWrite(any())).thenThrow(failure);
        LocalResourceStore failingStore =
                new LocalResourceStore(properties, resourceMapper, List.of(failingBackend), transactionTemplate, () -> 7L);

        assertThatThrownBy(() -> failingStore.begin(new ResourceLocation("skill/version"), ResourceMetadata.empty()))
                .isSameAs(failure);
        assertThat(resource.getStatus()).isEqualTo(ResourceStatus.PENDING_DELETE);
    }

    @Test
    void commit_streamNotClosed_abortsDraftAndRejects() throws Exception {
        stubTransactions();
        stubRegister();
        stubLoadedResource();
        stubMarkDeleted();
        ResourceDraft draft = store.begin(new ResourceLocation("skill/version"), ResourceMetadata.empty());
        draft.content().write(new byte[]{1, 2});

        assertThatThrownBy(() -> store.commit(draft))
                .isInstanceOfSatisfying(BusinessException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.SYSTEM_BUSY));
        assertThat(resource.getStatus()).isEqualTo(ResourceStatus.PENDING_DELETE);
        try (var files = Files.walk(tempDir)) {
            assertThat(files.filter(Files::isRegularFile)).isEmpty();
        }
    }

    @Test
    void commit_resourceNoLongerWriting_isReportedAsNotFoundAndLeavesFileForCleanup() throws Exception {
        stubTransactions();
        stubRegister();
        stubLoadedResource();
        ResourceDraft draft = store.begin(new ResourceLocation("skill/version"), ResourceMetadata.empty());
        draft.content().close();
        resource.setStatus(ResourceStatus.PENDING_DELETE);

        assertThatThrownBy(() -> store.commit(draft))
                .isInstanceOfSatisfying(BusinessException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.FILE_NOT_FOUND));
        assertThat(resource.getStatus()).isEqualTo(ResourceStatus.PENDING_DELETE);
        try (var files = Files.walk(tempDir)) {
            assertThat(files.filter(Files::isRegularFile)).hasSize(1);
        }
    }

    @Test
    void abort_afterCommit_keepsResourceReadable() throws Exception {
        stubTransactions();
        stubRegister();
        stubLoadedResource();
        stubCommit();
        ResourceDraft draft = store.begin(new ResourceLocation("skill/version"),
                new ResourceMetadata("application/zip", 1L));
        try (var output = draft.content()) {
            output.write(1);
        }
        Long resourceId = store.commit(draft);

        store.abort(draft);

        assertThat(resourceId).isEqualTo(17L);
        assertThat(resource.getStatus()).isEqualTo(ResourceStatus.ACTIVE);
        try (var files = Files.walk(tempDir)) {
            assertThat(files.filter(Files::isRegularFile)).hasSize(1);
        }
    }
}
