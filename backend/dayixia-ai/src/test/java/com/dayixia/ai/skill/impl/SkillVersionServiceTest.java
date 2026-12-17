package com.dayixia.ai.skill.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.dayixia.ai.skill.api.SkillPinQuery;
import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.api.enums.SkillVersionStatus;
import com.dayixia.ai.skill.config.SkillVersionProperties;
import com.dayixia.ai.skill.converter.SkillConverter;
import com.dayixia.ai.skill.converter.SkillConverterImpl;
import com.dayixia.ai.skill.converter.SkillVersionConverter;
import com.dayixia.ai.skill.converter.SkillVersionConverterImpl;
import com.dayixia.ai.skill.domain.StoredPackage;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.ai.skill.entity.AiSkillVersion;
import com.dayixia.ai.skill.importer.SkillPackageReader;
import com.dayixia.ai.skill.mapper.AiSkillFileMapper;
import com.dayixia.ai.skill.mapper.AiSkillMapper;
import com.dayixia.ai.skill.mapper.AiSkillVersionMapper;
import com.dayixia.ai.skill.service.SkillVersionDiffService;
import com.dayixia.ai.skill.storage.ResourceSkillStorage;
import com.dayixia.ai.skill.support.SkillDigest;
import com.dayixia.ai.skill.support.SkillLockTemplate;
import com.dayixia.ai.skill.support.SkillMetadataCodec;
import com.dayixia.ai.skill.support.SkillStorageCleaner;
import com.dayixia.ai.support.ExtParamsCodec;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.common.tx.TransactionHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 验证技能版本发布、编辑和资源管理行为。
 */
@ExtendWith(MockitoExtension.class)
class SkillVersionServiceTest {

    @Mock
    private AiSkillMapper skillMapper;
    @Mock
    private AiSkillVersionMapper versionMapper;
    @Mock
    private AiSkillFileMapper fileMapper;
    @Mock
    private ResourceSkillStorage storage;
    @Mock
    private SkillStorageCleaner storageCleaner;
    @Mock
    private SkillLockTemplate lockTemplate;
    @Mock
    private SkillPinQuery skillPinQuery;
    @Mock
    private SkillMetadataCodec metadataCodec;
    @Mock
    private SkillVersionDiffService diffService;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private TransactionHelper transactionHelper;

    private SkillVersionService service;

    private static AiSkill skill(Long currentVersionId) {
        AiSkill skill = new AiSkill();
        skill.setId(1L);
        skill.setName("sample-skill");
        skill.setStatus(EnabledStatus.ENABLED);
        skill.setCurrentVersionId(currentVersionId);
        return skill;
    }

    private static AiSkillVersion version(Long id, int revision, SkillVersionStatus status,
                                          String digest, String description) {
        AiSkillVersion version = new AiSkillVersion();
        version.setId(id);
        version.setSkillId(1L);
        version.setRevision(revision);
        version.setResourceId(id);
        version.setPackageDigest(digest);
        version.setDescriptionSnapshot(description);
        version.setWhenToUseSnapshot("");
        version.setMetadataSnapshot("{}");
        version.setEntrySize(4);
        version.setEntrySha256("sha");
        version.setFileCount(0);
        version.setTotalSize(4);
        version.setSourceType(SkillSourceType.UPLOAD);
        version.setSourceUrl("");
        version.setSourceRef("");
        version.setSourcePath("");
        version.setPublishStatus(status);
        version.setBaseVersionId(0L);
        version.setPublishNote("");
        version.setDeleted(0);
        return version;
    }

    @BeforeEach
    void setUp() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "test");
        TableInfoHelper.initTableInfo(assistant, AiSkillVersion.class);
        TableInfoHelper.initTableInfo(assistant, AiSkill.class);
        SkillConverter converter = new SkillConverterImpl(
                new SkillMetadataCodec(new ExtParamsCodec(new ObjectMapper())));
        SkillVersionConverter versionConverter = new SkillVersionConverterImpl();
        service = new SkillVersionService(skillMapper, versionMapper, fileMapper, storage, storageCleaner, converter,
                versionConverter, lockTemplate, skillPinQuery, metadataCodec, diffService, new SkillVersionProperties(5),
                eventPublisher, transactionHelper);
        lenient().doAnswer(invocation -> ((Supplier<?>) invocation.getArgument(1)).get())
                .when(lockTemplate).executeInNewTransaction(anyLong(), any(Supplier.class));
        lenient().doAnswer(invocation -> {
            ((Runnable) invocation.getArgument(1)).run();
            return null;
        }).when(lockTemplate).executeInNewTransaction(anyLong(), any(Runnable.class));
    }

    @Test
    void publishEditVersion_assignsNextRevisionAndSwitchesCurrentSnapshot() {
        AiSkill skill = skill(10L);
        AiSkillVersion current = version(10L, 1, SkillVersionStatus.PUBLISHED, "old-digest", "old description");
        AiSkillVersion edit = version(11L, 0, SkillVersionStatus.EDIT, "new-digest", "new description");
        when(skillMapper.selectDetailById(1L)).thenReturn(skill);
        when(versionMapper.selectEditBySkill(1L)).thenReturn(edit);
        when(versionMapper.selectMaxPublishedRevision(1L)).thenReturn(2);
        when(versionMapper.selectById(10L)).thenReturn(current);
        when(versionMapper.update(any(AiSkillVersion.class),
                ArgumentMatchers.<Wrapper<AiSkillVersion>>any())).thenReturn(1);
        when(skillMapper.switchCurrentVersion(any(AiSkill.class), eq(10L))).thenReturn(1);
        when(versionMapper.selectPublishedBySkill(1L)).thenReturn(List.of(current));

        var result = service.publishEditVersion(1L, "release note", 7L);

        assertThat(result.id()).isEqualTo(11L);
        assertThat(result.revision()).isEqualTo(3);
        assertThat(result.status()).isEqualTo("PUBLISHED");
        assertThat(result.current()).isTrue();
        ArgumentCaptor<AiSkill> skillCaptor = ArgumentCaptor.forClass(AiSkill.class);
        verify(skillMapper).switchCurrentVersion(skillCaptor.capture(), eq(10L));
        assertThat(skillCaptor.getValue().getCurrentVersionId()).isEqualTo(11L);
        assertThat(skillCaptor.getValue().getRevision()).isEqualTo(3);
        assertThat(skillCaptor.getValue().getResourceId()).isEqualTo(11L);
        assertThat(skillCaptor.getValue().getDescription()).isEqualTo("new description");
        assertThat(skillCaptor.getValue().getUpdateUserId()).isNull();
        assertThat(edit.getPublishStatus()).isEqualTo(SkillVersionStatus.PUBLISHED);
        assertThat(edit.getPublishNote()).isEqualTo("release note");
        ArgumentCaptor<AiSkillVersion> versionPatch = ArgumentCaptor.forClass(AiSkillVersion.class);
        verify(versionMapper).update(versionPatch.capture(), ArgumentMatchers.<Wrapper<AiSkillVersion>>any());
        assertThat(versionPatch.getValue().getRevision()).isEqualTo(3);
        assertThat(versionPatch.getValue().getPublishStatus()).isEqualTo(SkillVersionStatus.PUBLISHED);
        assertThat(versionPatch.getValue().getPublishedUserId()).isEqualTo(7L);
        assertThat(versionPatch.getValue().getPublishedTime()).isNotNull();
        assertThat(versionPatch.getValue().getPublishNote()).isEqualTo("release note");
        assertThat(versionPatch.getValue().getUpdateUserId()).isNull();
        assertThat(versionPatch.getValue().getUpdateTime()).isNull();
    }

    @Test
    void discardEditVersion_logicallyDeletesEditAndRequestsCleanup() {
        AiSkill skill = skill(10L);
        AiSkillVersion edit = version(11L, 0, SkillVersionStatus.EDIT, "new-digest", "new description");
        edit.setResourceId(21L);
        when(skillMapper.selectDetailById(1L)).thenReturn(skill);
        when(versionMapper.selectEditBySkill(1L)).thenReturn(edit);
        when(versionMapper.update(any(AiSkillVersion.class),
                ArgumentMatchers.<Wrapper<AiSkillVersion>>any())).thenReturn(1);

        service.discardEditVersion(1L, 7L);

        ArgumentCaptor<AiSkillVersion> patchCaptor = ArgumentCaptor.forClass(AiSkillVersion.class);
        verify(versionMapper).update(patchCaptor.capture(), ArgumentMatchers.<Wrapper<AiSkillVersion>>any());
        assertThat(patchCaptor.getValue().getUpdateUserId()).isNull();
        assertThat(patchCaptor.getValue().getUpdateTime()).isNull();
        assertThat(patchCaptor.getValue().getDeleted()).isNull();
        verify(fileMapper).deleteByVersionId(11L);
        verify(storageCleaner).requestDelete(21L);
    }

    @Test
    void publishEditVersion_equalSnapshotRejectsWithoutSwitch() {
        AiSkill skill = skill(10L);
        AiSkillVersion current = version(10L, 1, SkillVersionStatus.PUBLISHED, "same", "description");
        AiSkillVersion edit = version(11L, 0, SkillVersionStatus.EDIT, "same", "description");
        when(skillMapper.selectDetailById(1L)).thenReturn(skill);
        when(versionMapper.selectEditBySkill(1L)).thenReturn(edit);
        when(versionMapper.selectMaxPublishedRevision(1L)).thenReturn(1);
        when(versionMapper.selectById(10L)).thenReturn(current);

        assertThatThrownBy(() -> service.publishEditVersion(1L, null, 7L))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getErrorCode())
                        .isEqualTo(ErrorCode.SKILL_VERSION_STATE_INVALID));

        verify(versionMapper, never())
                .update(any(AiSkillVersion.class), ArgumentMatchers.<Wrapper<AiSkillVersion>>any());
        verify(skillMapper, never()).switchCurrentVersion(any(), any());
    }

    @Test
    void ensureEditVersion_copiesCurrentPublishedSnapshotToNewDraft() {
        byte[] entry = "# body".getBytes(StandardCharsets.UTF_8);
        AiSkill skill = skill(10L);
        AiSkillVersion current = version(10L, 1, SkillVersionStatus.PUBLISHED, "base-digest", "published");
        current.setEntrySize(entry.length);
        current.setEntrySha256(SkillDigest.sha256(entry));
        current.setDescriptionSnapshot("published");
        current.setResourceId(10L);
        when(skillMapper.selectDetailById(1L)).thenReturn(skill);
        when(versionMapper.selectEditBySkill(1L)).thenReturn(null);
        when(versionMapper.selectById(10L)).thenReturn(current);
        when(versionMapper.selectRawById(10L)).thenReturn(current);
        when(fileMapper.selectByVersionId(10L)).thenReturn(List.of());
        when(fileMapper.selectByVersionId(20L)).thenReturn(List.of());
        when(storage.readVerified(10L, SkillPackageReader.ENTRY_FILE, entry.length,
                current.getEntrySha256())).thenReturn(entry);
        when(storage.store(eq("sample-skill"), eq(0), anyMap())).thenReturn(new StoredPackage(20L, 0, entry.length));
        when(storage.readVerified(20L, SkillPackageReader.ENTRY_FILE, entry.length,
                current.getEntrySha256())).thenReturn(entry);
        when(metadataCodec.decode("{}")).thenReturn(Map.of());
        doAnswer(invocation -> {
            ((AiSkillVersion) invocation.getArgument(0)).setId(20L);
            return 1;
        }).when(versionMapper).insert(any(AiSkillVersion.class));

        var result = service.ensureEditVersion(1L, null, false, 7L);

        assertThat(result.id()).isEqualTo(20L);
        assertThat(result.revision()).isZero();
        assertThat(result.status()).isEqualTo("EDIT");
        assertThat(result.baseVersionId()).isEqualTo(10L);
        assertThat(result.description()).isEqualTo("published");
        ArgumentCaptor<AiSkillVersion> saved = ArgumentCaptor.forClass(AiSkillVersion.class);
        verify(versionMapper).insert(saved.capture());
        assertThat(saved.getValue().getPublishStatus()).isEqualTo(SkillVersionStatus.EDIT);
        assertThat(saved.getValue().getResourceId()).isEqualTo(20L);
        assertThat(saved.getValue().getBaseVersionId()).isEqualTo(10L);
        verify(storageCleaner, never()).requestDelete(10L);
    }
}
