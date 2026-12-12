package com.dayixia.ai.skill.staging.storage;

import com.dayixia.ai.skill.config.SkillStagingProperties;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.util.unit.DataSize;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LocalStagingStorageTest {

    @TempDir
    Path tempDir;

    @Test
    void reserveBatch_countsExistingAndConcurrentReservationsAgainstTotalLimit() throws Exception {
        LocalStagingStorage storage = new LocalStagingStorage(new SkillStagingProperties(
                tempDir.toString(), Duration.ofHours(1), Duration.ofMinutes(10),
                DataSize.ofBytes(10), DataSize.ofBytes(10), true));

        storage.reserveBatch("a".repeat(32), 6);
        Path firstArchive = storage.createBatchArchive("a".repeat(32));
        Files.write(firstArchive, new byte[4]);
        storage.reserveBatch("b".repeat(32), 4);

        assertThatThrownBy(() -> storage.reserveBatch("c".repeat(32), 1))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.FILE_SIZE_EXCEEDED));
    }

    @Test
    void releaseBatchReservation_freesUnusedReservedCapacity() {
        LocalStagingStorage storage = new LocalStagingStorage(new SkillStagingProperties(
                tempDir.toString(), Duration.ofHours(1), Duration.ofMinutes(10),
                DataSize.ofBytes(10), DataSize.ofBytes(10), true));

        storage.reserveBatch("a".repeat(32), 8);
        storage.releaseBatchReservation("a".repeat(32));

        storage.reserveBatch("b".repeat(32), 10);
    }
}
