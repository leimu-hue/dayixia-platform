package com.dayixia.ai.skill.service;

import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.api.model.SkillImportCandidateVO;
import com.dayixia.ai.skill.api.model.SkillImportResultVO;
import com.dayixia.ai.skill.api.model.SkillRemoteImportRequest;
import com.dayixia.ai.skill.domain.SkillFrontmatter;
import com.dayixia.ai.skill.domain.SkillPackage;
import com.dayixia.ai.skill.domain.SkillSourcePayload;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.ai.skill.importer.SkillPackageReader;
import com.dayixia.ai.skill.importer.SkillSourceTypeResolver;
import com.dayixia.ai.skill.importer.exception.SkillPathRequiredException;
import com.dayixia.ai.skill.importer.source.SkillSourceStrategy;
import com.dayixia.ai.skill.importer.source.SkillSourceStrategyRegistry;
import com.dayixia.ai.skill.mapper.AiSkillMapper;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 导入编排测试（对应测试计划 2.2、2.5）：多技能包、同步限制与改名拒绝。
 */
@ExtendWith(MockitoExtension.class)
class SkillImportServiceTest {

    @Mock
    private SkillSourceStrategyRegistry strategyRegistry;
    @Mock
    private SkillSourceTypeResolver sourceTypeResolver;
    @Mock
    private SkillPackageReader packageReader;
    @Mock
    private SkillPackageWriter packageWriter;
    @Mock
    private AiSkillMapper skillMapper;
    @Mock
    private SkillSourceStrategy strategy;

    private SkillImportService importService;

    private static AiSkill skill(SkillSourceType sourceType, String sourceUrl) {
        AiSkill skill = new AiSkill();
        skill.setId(1L);
        skill.setName("admin-page-builder");
        skill.setSourceType(sourceType);
        skill.setSourceUrl(sourceUrl);
        skill.setSourceRef("main");
        skill.setSourcePath("admin");
        return skill;
    }

    @BeforeEach
    void setUp() {
        importService = new SkillImportService(strategyRegistry, sourceTypeResolver, packageReader, packageWriter,
                skillMapper);
    }

    @Test
    void importRemote_multiSkillPackageReturnsCandidatesWithoutWriting() {
        SkillSourcePayload payload = new SkillSourcePayload("PK".getBytes(UTF_8), "skills.zip",
                SkillSourceType.GITHUB, "https://github.com/dayixia/skills", "main", "");
        when(sourceTypeResolver.resolve(any(String.class))).thenReturn(SkillSourceType.GITHUB);
        when(strategyRegistry.get(SkillSourceType.GITHUB)).thenReturn(strategy);
        when(strategy.fetch(any())).thenReturn(payload);
        when(packageReader.read(any(), eq("skills.zip"), isNull()))
                .thenThrow(new SkillPathRequiredException(
                        List.of(new SkillImportCandidateVO("skill-a", "skill-a")), List.of()));

        SkillImportResultVO result = importService.importRemote(
                new SkillRemoteImportRequest("https://github.com/dayixia/skills", null, null, false));

        assertThat(result.needPath()).isTrue();
        assertThat(result.created()).isFalse();
        assertThat(result.skill()).isNull();
        assertThat(result.candidates()).extracting("path").containsExactly("skill-a");
        verify(packageWriter, never()).write(any(), any(), any(Boolean.class));
    }

    @Test
    void resync_uploadSourceIsNotSyncable() {
        AiSkill skill = skill(SkillSourceType.UPLOAD, "");
        when(skillMapper.selectDetailById(1L)).thenReturn(skill);

        assertThatThrownBy(() -> importService.resync(1L))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.SKILL_SOURCE_NOT_SYNCABLE));
        verify(strategyRegistry, never()).get(any());
    }

    @Test
    void resync_missingSkillIsNotFound() {
        when(skillMapper.selectDetailById(9L)).thenReturn(null);

        assertThatThrownBy(() -> importService.resync(9L))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.SKILL_NOT_FOUND));
    }

    @Test
    void resync_renamedContentIsRejected() {
        AiSkill skill = skill(SkillSourceType.GITHUB, "https://github.com/dayixia/skills/tree/main/admin");
        when(skillMapper.selectDetailById(1L)).thenReturn(skill);
        when(strategyRegistry.get(SkillSourceType.GITHUB)).thenReturn(strategy);
        when(strategy.supportsResync()).thenReturn(true);
        when(strategy.resync(skill)).thenReturn(new SkillSourcePayload("PK".getBytes(UTF_8), "skills.zip",
                SkillSourceType.GITHUB, skill.getSourceUrl(), "main", "admin"));
        when(packageReader.read(any(), any(), any()))
                .thenReturn(new SkillPackage(new SkillFrontmatter("renamed-skill", "d", "", "{}"), "body",
                        List.of(), List.of()));

        assertThatThrownBy(() -> importService.resync(1L))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.SKILL_RESYNC_NAME_MISMATCH));
        verify(packageWriter, never()).write(any(), any(), any(Boolean.class));
    }
}
