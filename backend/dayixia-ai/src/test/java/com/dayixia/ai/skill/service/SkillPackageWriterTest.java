package com.dayixia.ai.skill.service;

import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.converter.SkillConverter;
import com.dayixia.ai.skill.domain.SkillFrontmatter;
import com.dayixia.ai.skill.domain.SkillPackage;
import com.dayixia.ai.skill.domain.SkillSourcePayload;
import com.dayixia.ai.skill.domain.StoredPackage;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.ai.skill.mapper.AiSkillFileMapper;
import com.dayixia.ai.skill.mapper.AiSkillMapper;
import com.dayixia.ai.skill.storage.ResourceSkillStorage;
import com.dayixia.ai.skill.support.SkillStorageCleaner;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SkillPackageWriterTest {

    private static final String SKILL_NAME = "sample-skill";
    private static final Long NEW_RESOURCE_ID = 17L;

    @Mock
    private AiSkillMapper skillMapper;
    @Mock
    private AiSkillFileMapper fileMapper;
    @Mock
    private ResourceSkillStorage storage;
    @Mock
    private SkillConverter converter;
    @Mock
    private TransactionTemplate transactionTemplate;

    private SkillPackageWriter writer;

    @BeforeEach
    void setUp() {
        writer = new SkillPackageWriter(skillMapper, fileMapper, storage,
                new SkillStorageCleaner(storage), converter, transactionTemplate);
        doAnswer(invocation -> ((TransactionCallback<?>) invocation.getArgument(0))
                .doInTransaction(mock(TransactionStatus.class)))
                .when(transactionTemplate).execute(any(TransactionCallback.class));
    }

    @Test
    void write_concurrentOverwriteDoesNotReplaceNewerRevisionAndCleansUnusedResource() {
        AiSkill existing = new AiSkill();
        existing.setId(1L);
        existing.setName(SKILL_NAME);
        existing.setRevision(4);
        existing.setPackageDigest("previous-digest");
        existing.setResourceId(18L);

        SkillPackage skillPackage = new SkillPackage(
                new SkillFrontmatter(SKILL_NAME, "description", "", "{}"), "body", List.of(), List.of());
        SkillSourcePayload source = new SkillSourcePayload(SkillSourceType.GITHUB, "https://github.com/a/b", "main",
                "");
        when(skillMapper.selectByName(SKILL_NAME)).thenReturn(existing);
        when(storage.store(eq(SKILL_NAME), eq(5), anyMap()))
                .thenReturn(new StoredPackage(NEW_RESOURCE_ID, 0, 4));
        when(skillMapper.updatePackageIfRevisionMatches(any(AiSkill.class), eq(4))).thenReturn(0);

        assertThatThrownBy(() -> writer.write(skillPackage, source, "", true))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.DATA_CONFLICT));

        verify(skillMapper).updatePackageIfRevisionMatches(any(AiSkill.class), eq(4));
        verify(storage).delete(NEW_RESOURCE_ID);
        verifyNoInteractions(fileMapper);
    }
}
