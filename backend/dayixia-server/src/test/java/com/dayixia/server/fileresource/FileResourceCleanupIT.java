package com.dayixia.server.fileresource;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.fileresource.api.enums.CleanupReason;
import com.dayixia.fileresource.api.ResourceCleanupRunner;
import com.dayixia.fileresource.api.model.ResourceMetadata;
import com.dayixia.fileresource.api.model.ResourceRef;
import com.dayixia.fileresource.api.ResourceStore;
import com.dayixia.server.support.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.ByteArrayInputStream;
import java.io.InputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FileResourceCleanupIT extends IntegrationTestBase {

    @Autowired
    private ResourceStore resourceStore;
    @Autowired
    private ResourceCleanupRunner cleanupRunner;

    @Test
    void requestDelete_isIdempotentAndCleanupMarksRetainedTaskDone() throws Exception {
        byte[] content = {1, 2, 3, 4};
        ResourceRef ref = resourceStore.save(new ByteArrayInputStream(content),
                new ResourceMetadata("application/octet-stream", (long) content.length));

        resourceStore.requestDelete(ref, CleanupReason.OTHER);
        resourceStore.requestDelete(ref, CleanupReason.OTHER);

        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM file_resource_cleanup
                WHERE resource_ref = ? AND status = 'PENDING'
                """, Integer.class, ref.value())).isEqualTo(1);
        assertThat(cleanupRunner.cleanOneRound()).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM file_resource_cleanup
                WHERE resource_ref = ? AND status = 'DONE'
                """, Integer.class, ref.value())).isEqualTo(1);
        assertThatThrownBy(() -> resourceStore.openRead(ref))
                .isInstanceOfSatisfying(BusinessException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.FILE_NOT_FOUND));
    }

    @Test
    void cleanOneRound_removesSavedResourceAndRecordsSuccess() throws Exception {
        ResourceRef ref = resourceStore.save(new ByteArrayInputStream(new byte[]{1}),
                new ResourceMetadata("", 1L));
        try (InputStream ignored = resourceStore.openRead(ref)) {
            assertThat(ignored).isNotNull();
        }
        resourceStore.requestDelete(ref, CleanupReason.OTHER);

        assertThat(cleanupRunner.cleanOneRound()).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT status FROM file_resource_cleanup WHERE resource_ref = ?
                """, String.class, ref.value())).isEqualTo("DONE");
    }
}
