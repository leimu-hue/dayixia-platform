package com.dayixia.server.fileresource;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.fileresource.api.ResourceCleanupRunner;
import com.dayixia.fileresource.api.ResourceStore;
import com.dayixia.fileresource.api.enums.CleanupReason;
import com.dayixia.fileresource.api.model.ResourceLocation;
import com.dayixia.fileresource.api.model.ResourceMetadata;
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
        Long resourceId = resourceStore.save(new ResourceLocation("test/resource"), new ByteArrayInputStream(content),
                new ResourceMetadata("application/octet-stream", (long) content.length));

        resourceStore.delete(resourceId, CleanupReason.OTHER);
        resourceStore.delete(resourceId, CleanupReason.OTHER);

        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM file_resource
                WHERE id = ? AND status = 'PENDING_DELETE'
                """, Integer.class, resourceId)).isEqualTo(1);
        assertThat(cleanupRunner.cleanOneRound()).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM file_resource
                WHERE id = ? AND status = 'PURGED'
                """, Integer.class, resourceId)).isEqualTo(1);
        assertThatThrownBy(() -> resourceStore.openRead(resourceId))
                .isInstanceOfSatisfying(BusinessException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.FILE_NOT_FOUND));
    }

    @Test
    void cleanOneRound_removesSavedResourceAndRecordsSuccess() throws Exception {
        Long resourceId = resourceStore.save(new ResourceLocation("test/resource"),
                new ByteArrayInputStream(new byte[]{1}), new ResourceMetadata("", 1L));
        try (InputStream ignored = resourceStore.openRead(resourceId)) {
            assertThat(ignored).isNotNull();
        }
        resourceStore.delete(resourceId, CleanupReason.OTHER);

        assertThat(cleanupRunner.cleanOneRound()).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT status FROM file_resource WHERE id = ?
                """, String.class, resourceId)).isEqualTo("PURGED");
    }

}
