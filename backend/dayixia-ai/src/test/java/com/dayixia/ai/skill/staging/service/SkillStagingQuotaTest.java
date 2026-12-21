package com.dayixia.ai.skill.staging.service;

import com.dayixia.ai.skill.config.SkillStagingProperties;
import com.dayixia.ai.skill.config.SkillStorageProperties;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.fileresource.api.ResourceStore;
import com.dayixia.fileresource.api.model.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class SkillStagingQuotaTest {

    private static SkillStagingQuota quota(ResourceStore resourceStore) {
        SkillStagingProperties properties = new SkillStagingProperties(null, null, DataSize.ofBytes(10),
                DataSize.ofBytes(10), true);
        return new SkillStagingQuota(properties, new SkillStorageProperties("skill"), resourceStore);
    }

    @Test
    void reserve_countsCommittedUsageAndOtherActiveReservations() {
        ResourceStore resourceStore = mock(ResourceStore.class);
        when(resourceStore.sumSize(new ResourceLocation("skill/staging"))).thenReturn(2L);
        SkillStagingQuota quota = quota(resourceStore);

        quota.reserve("batch-1", 5);

        assertThatThrownBy(() -> quota.reserve("batch-2", 4))
                .isInstanceOfSatisfying(BusinessException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.FILE_SIZE_EXCEEDED));
        verify(resourceStore, times(2)).sumSize(new ResourceLocation("skill/staging"));
    }

    @Test
    void release_freesReservedCapacity() {
        ResourceStore resourceStore = mock(ResourceStore.class);
        when(resourceStore.sumSize(new ResourceLocation("skill/staging"))).thenReturn(0L);
        SkillStagingQuota quota = quota(resourceStore);
        quota.reserve("batch-1", 8);

        quota.release("batch-1");
        quota.reserve("batch-2", 10);

        assertThatThrownBy(() -> quota.reserve("batch-3", 1))
                .isInstanceOfSatisfying(BusinessException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.FILE_SIZE_EXCEEDED));
    }
}
