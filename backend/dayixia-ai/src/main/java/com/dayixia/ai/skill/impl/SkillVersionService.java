package com.dayixia.ai.skill.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.dayixia.ai.skill.api.SkillPinQuery;
import com.dayixia.ai.skill.api.SkillVersionQuery;
import com.dayixia.ai.skill.api.enums.SkillVersionStatus;
import com.dayixia.ai.skill.api.event.SkillVersionsExpiredEvent;
import com.dayixia.ai.skill.api.model.*;
import com.dayixia.ai.skill.config.SkillVersionProperties;
import com.dayixia.ai.skill.converter.SkillConverter;
import com.dayixia.ai.skill.converter.SkillVersionConverter;
import com.dayixia.ai.skill.domain.*;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.ai.skill.entity.AiSkillFile;
import com.dayixia.ai.skill.entity.AiSkillVersion;
import com.dayixia.ai.skill.importer.SkillPackageReader;
import com.dayixia.ai.skill.mapper.AiSkillFileMapper;
import com.dayixia.ai.skill.mapper.AiSkillMapper;
import com.dayixia.ai.skill.mapper.AiSkillVersionMapper;
import com.dayixia.ai.skill.service.SkillVersionDiffService;
import com.dayixia.ai.skill.storage.ResourceSkillStorage;
import com.dayixia.ai.support.archive.exception.ArchiveException;
import com.dayixia.ai.support.archive.util.ArchivePaths;
import com.dayixia.ai.skill.support.SkillDigest;
import com.dayixia.ai.skill.support.SkillLockTemplate;
import com.dayixia.ai.skill.support.SkillMetadataCodec;
import com.dayixia.ai.skill.support.SkillStorageCleaner;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.PageParams;
import com.dayixia.common.PageResult;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * 管理技能版本的创建、编辑、发布、查询与清理，并实现运行时版本查询契约。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SkillVersionService implements SkillVersionQuery {

    private static final String ENTRY_FILE = SkillPackageReader.ENTRY_FILE;
    private static final int MAX_RESOURCE_PATH_LENGTH = 255;

    private final AiSkillMapper skillMapper;
    private final AiSkillVersionMapper versionMapper;
    private final AiSkillFileMapper fileMapper;
    private final ResourceSkillStorage storage;
    private final SkillStorageCleaner storageCleaner;
    private final SkillConverter converter;
    private final SkillVersionConverter versionConverter;
    private final SkillLockTemplate lockTemplate;
    private final SkillPinQuery skillPinQuery;
    private final SkillMetadataCodec metadataCodec;
    private final SkillVersionDiffService diffService;
    private final SkillVersionProperties properties;
    private final ApplicationEventPublisher eventPublisher;
    private final PlatformTransactionManager transactionManager;

    /**
     * 分页查询技能版本。
     *
     * @param skillId 技能 ID
     * @param status  可选发布状态码
     * @param page    页码
     * @param size    每页条数
     * @return 分页版本列表
     */
    public PageResult<SkillVersionVO> listVersions(Long skillId, String status, Integer page, Integer size) {
        AiSkill skill = requireSkill(skillId);
        SkillVersionStatus requestedStatus = statusOf(status);
        PageParams params = PageParams.normalize(page, size);
        IPage<AiSkillVersion> result = versionMapper.selectPageBySkill(
                new Page<>(params.page(), params.size()), skillId, requestedStatus);
        List<AiSkillVersion> versions = result.getRecords();
        Map<Long, Long> counts = activeSessionCounts(versions);
        Map<Long, AiSkillVersion> baseVersions = baseVersions(versions);
        List<SkillVersionVO> list = versions.stream()
                .map(version -> versionConverter.toVersionVO(skill, version, baseVersions.get(version.getBaseVersionId()),
                        counts.getOrDefault(version.getId(), 0L)))
                .toList();
        return new PageResult<>(result.getTotal(), params.page(), params.size(), list);
    }

    /**
     * 查询指定技能版本详情。
     *
     * @param skillId   技能 ID
     * @param versionId 版本 ID
     * @return 版本详情
     */
    public SkillVersionDetailVO versionDetail(Long skillId, Long versionId) {
        AiSkill skill = requireSkill(skillId);
        AiSkillVersion version = requireVersion(skillId, versionId);
        return toVersionDetail(skill, version);
    }

    /**
     * 读取指定版本中的资源文件。
     *
     * @param skillId   技能 ID
     * @param versionId 版本 ID
     * @param path      资源相对路径
     * @return 资源内容
     */
    public SkillResourceVO readVersionResource(Long skillId, Long versionId, String path) {
        String normalized = normalizeResourcePath(path);
        requireSkill(skillId);
        AiSkillVersion version = requireVersion(skillId, versionId);
        return readResource(version, normalized);
    }

    /**
     * 读取指定版本的入口文件正文。
     *
     * @param skillId   技能 ID
     * @param versionId 版本 ID
     * @return 入口文件正文
     */
    public String readVersionEntry(Long skillId, Long versionId) {
        requireSkill(skillId);
        return readEntry(requireVersion(skillId, versionId));
    }

    /**
     * 比较目标版本与基准版本。
     *
     * @param skillId      技能 ID
     * @param versionId    目标版本 ID
     * @param baseVersionId 基准版本 ID；为空时按目标版本的基础版本解析
     * @return 版本差异
     */
    public SkillVersionCompareVO compareVersion(Long skillId, Long versionId, Long baseVersionId) {
        AiSkill skill = requireSkill(skillId);
        AiSkillVersion target = requireVersion(skillId, versionId);
        AiSkillVersion base = resolveBaseVersion(skill, target, baseVersionId);
        if (Objects.equals(base.getId(), target.getId())) {
            throw new BusinessException(ErrorCode.SKILL_VERSION_STATE_INVALID);
        }
        String baseEntry = readEntry(base);
        String targetEntry = readEntry(target);
        SkillEntryDiff entryDiff = diffService.diffEntry(baseEntry, targetEntry);
        List<SkillVersionResourceChangeVO> changes = diffService.diffResources(
                fileMapper.selectByVersionId(base.getId()), fileMapper.selectByVersionId(target.getId()));
        return new SkillVersionCompareVO(versionConverter.toVersionSummary(base),
                versionConverter.toVersionSummary(target),
                entryDiff.changed(), entryDiff.text(),
                entryDiff.truncated(), changes);
    }

    /**
     * 确保技能有基于指定版本的编辑版本。
     *
     * @param skillId       技能 ID
     * @param baseVersionId 基础版本 ID；为空时使用当前已发布版本
     * @param overwrite     是否覆盖现有编辑版本
     * @param operatorId    操作人 ID
     * @return 编辑版本详情
     */
    public SkillVersionDetailVO ensureEditVersion(Long skillId, Long baseVersionId, boolean overwrite,
                                                   Long operatorId) {
        return lockTemplate.executeInNewTransaction(skillId, () -> {
            AiSkill skill = requireSkill(skillId);
            AiSkillVersion edit = versionMapper.selectEditBySkill(skillId);
            AiSkillVersion base = resolveEnsureBase(skill, edit, baseVersionId);
            if (edit != null && baseVersionId == null) {
                return toVersionDetail(skill, edit);
            }
            if (edit != null && Objects.equals(edit.getBaseVersionId(), base.getId()) && !overwrite) {
                return toVersionDetail(skill, edit);
            }
            if (edit != null && !overwrite) {
                throw new BusinessException(ErrorCode.SKILL_VERSION_STATE_INVALID);
            }
            return replaceEditWithVersion(skill, edit, base, operatorId);
        });
    }

    /**
     * 发布技能当前编辑版本。
     *
     * @param skillId    技能 ID
     * @param note       发布说明
     * @param operatorId 操作人 ID
     * @return 已发布版本
     */
    public SkillVersionVO publishEditVersion(Long skillId, String note, Long operatorId) {
        if (note != null && note.length() > 255) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "note");
        }
        return lockTemplate.executeInNewTransaction(skillId, () -> {
            AiSkill skill = requireSkill(skillId);
            AiSkillVersion edit = versionMapper.selectEditBySkill(skillId);
            if (edit == null) {
                throw new BusinessException(ErrorCode.SKILL_VERSION_STATE_INVALID);
            }
            int maxRevision = versionMapper.selectMaxPublishedRevision(skillId);
            if (maxRevision == Integer.MAX_VALUE) {
                throw new BusinessException(ErrorCode.DATA_CONFLICT);
            }
            AiSkillVersion current = currentVersion(skill);
            if (current != null && sameContent(current, edit)) {
                throw new BusinessException(ErrorCode.SKILL_VERSION_STATE_INVALID);
            }
            Long previousVersionId = valueOrZero(skill.getCurrentVersionId());
            int revision = maxRevision + 1;
            edit.setRevision(revision);
            edit.setPublishStatus(SkillVersionStatus.PUBLISHED);
            edit.setPublishedUserId(operatorId == null ? 0L : operatorId);
            edit.setPublishedTime(java.time.LocalDateTime.now());
            edit.setPublishNote(note == null ? "" : note);
            edit.setUpdateUserId(operatorId == null ? 0L : operatorId);
            int updated;
            try {
                updated = versionMapper.update(null, com.baomidou.mybatisplus.core.toolkit.Wrappers
                        .<AiSkillVersion>lambdaUpdate()
                        .eq(AiSkillVersion::getId, edit.getId())
                        .eq(AiSkillVersion::getRevision, 0)
                        .eq(AiSkillVersion::getPublishStatus, SkillVersionStatus.EDIT)
                        .eq(AiSkillVersion::getDeleted, 0)
                        .set(AiSkillVersion::getRevision, revision)
                        .set(AiSkillVersion::getPublishStatus, SkillVersionStatus.PUBLISHED)
                        .set(AiSkillVersion::getPublishedUserId, edit.getPublishedUserId())
                        .set(AiSkillVersion::getPublishedTime, edit.getPublishedTime())
                        .set(AiSkillVersion::getPublishNote, edit.getPublishNote())
                        .set(AiSkillVersion::getUpdateUserId, edit.getUpdateUserId())
                        .set(AiSkillVersion::getUpdateTime, edit.getPublishedTime()));
            } catch (DuplicateKeyException e) {
                throw new BusinessException(ErrorCode.DATA_CONFLICT, e);
            }
            if (updated == 0) {
                throw new BusinessException(ErrorCode.DATA_CONFLICT);
            }
            versionConverter.applyVersionSnapshot(edit, skill);
            skill.setCurrentVersionId(edit.getId());
            skill.setRevision(revision);
            skill.setUpdateUserId(operatorId == null ? 0L : operatorId);
            if (skillMapper.switchCurrentVersion(skill, previousVersionId) == 0) {
                throw new BusinessException(ErrorCode.DATA_CONFLICT);
            }
            pruneAfterSwitch(skillId, properties.retentionCount());
            log.info("Skill version published skillId={} versionId={} revision={}", skillId, edit.getId(), revision);
            AiSkillVersion base = edit.getBaseVersionId() == null || edit.getBaseVersionId() == 0
                    ? null : versionMapper.selectRawById(edit.getBaseVersionId());
            return versionConverter.toVersionVO(skill, edit, base, 0L);
        });
    }

    /**
     * 丢弃技能当前编辑版本。
     *
     * @param skillId    技能 ID
     * @param operatorId 操作人 ID
     */
    public void discardEditVersion(Long skillId, Long operatorId) {
        lockTemplate.executeInNewTransaction(skillId, () -> {
            requireSkill(skillId);
            AiSkillVersion edit = versionMapper.selectEditBySkill(skillId);
            if (edit == null) {
                throw new BusinessException(ErrorCode.SKILL_VERSION_NOT_FOUND);
            }
            edit.setUpdateUserId(operatorId == null ? 0L : operatorId);
            int discarded = versionMapper.update(null, com.baomidou.mybatisplus.core.toolkit.Wrappers
                    .<AiSkillVersion>lambdaUpdate()
                    .eq(AiSkillVersion::getId, edit.getId())
                    .eq(AiSkillVersion::getRevision, 0)
                    .eq(AiSkillVersion::getPublishStatus, SkillVersionStatus.EDIT)
                    .eq(AiSkillVersion::getDeleted, 0)
                    .set(AiSkillVersion::getDeleted, 1)
                    .set(AiSkillVersion::getUpdateUserId, edit.getUpdateUserId())
                    .set(AiSkillVersion::getUpdateTime, java.time.LocalDateTime.now()));
            if (discarded == 0) {
                throw new BusinessException(ErrorCode.DATA_CONFLICT);
            }
            fileMapper.deleteByVersionId(edit.getId());
            storageCleaner.requestDelete(edit.getResourceId());
        });
    }

    /**
     * 切换当前版本后按保留数量清理未固定的历史版本。
     *
     * @param skillId        技能 ID
     * @param retentionCount 当前版本之外的历史版本保留数
     */
    public void pruneAfterSwitch(Long skillId, int retentionCount) {
        AiSkill skill = requireSkill(skillId);
        List<AiSkillVersion> published = versionMapper.selectPublishedBySkill(skillId);
        int retainedHistoryCount = Math.max(0, retentionCount);
        int keepCount = retainedHistoryCount + 1;
        if (published.size() <= keepCount) {
            return;
        }
        List<AiSkillVersion> history = published.stream()
                .filter(version -> !Objects.equals(skill.getCurrentVersionId(), version.getId())).toList();
        if (history.size() <= retainedHistoryCount) {
            return;
        }
        List<AiSkillVersion> candidates = new ArrayList<>(history.subList(retainedHistoryCount, history.size()));
        Collections.reverse(candidates);
        Set<Long> candidateIds = candidates.stream().map(AiSkillVersion::getId).collect(java.util.stream.Collectors.toSet());
        Set<Long> pinned = skillPinQuery.findActivePinnedVersionIds(candidateIds);
        List<Long> expired = new ArrayList<>();
        for (AiSkillVersion candidate : candidates) {
            if (pinned.contains(candidate.getId())) {
                continue;
            }
            candidate.setDeleted(1);
            if (versionMapper.update(null, com.baomidou.mybatisplus.core.toolkit.Wrappers
                    .<AiSkillVersion>lambdaUpdate()
                    .eq(AiSkillVersion::getId, candidate.getId())
                    .eq(AiSkillVersion::getDeleted, 0)
                    .set(AiSkillVersion::getDeleted, 1)
                    .set(AiSkillVersion::getUpdateUserId, 0L)
                    .set(AiSkillVersion::getUpdateTime, java.time.LocalDateTime.now())) == 0) {
                continue;
            }
            fileMapper.deleteByVersionId(candidate.getId());
            storageCleaner.requestDelete(candidate.getResourceId());
            expired.add(candidate.getId());
        }
        if (!expired.isEmpty()) {
            eventPublisher.publishEvent(new SkillVersionsExpiredEvent(skillId, expired));
            log.info("Expired skill versions skillId={} versionIds={}", skill.getId(), expired);
        }
    }

    /**
     * 逻辑删除技能的全部有效版本并登记资源清理。
     *
     * @param skillId 技能 ID
     */
    public void cleanupAllVersions(Long skillId) {
        List<AiSkillVersion> versions = versionMapper.selectActiveBySkill(skillId);
        for (AiSkillVersion version : versions) {
            int deleted = versionMapper.update(null, com.baomidou.mybatisplus.core.toolkit.Wrappers
                    .<AiSkillVersion>lambdaUpdate()
                    .eq(AiSkillVersion::getId, version.getId())
                    .eq(AiSkillVersion::getDeleted, 0)
                    .set(AiSkillVersion::getDeleted, 1)
                    .set(AiSkillVersion::getUpdateUserId, 0L)
                    .set(AiSkillVersion::getUpdateTime, java.time.LocalDateTime.now()));
            if (deleted == 0) {
                continue;
            }
            fileMapper.deleteByVersionId(version.getId());
            storageCleaner.requestDelete(version.getResourceId());
        }
    }

    /**
     * 将导入的技能包写入新建或现有技能的编辑版本。
     *
     * @param pkg        已解析技能包
     * @param source     来源信息
     * @param sourcePath 来源中的技能路径
     * @param overwrite  是否覆盖已有技能
     * @param operatorId 操作人 ID
     * @return 写入结果
     */
    public SkillWriteResult writeImportedPackage(SkillPackage pkg, SkillSourcePayload source, String sourcePath,
                                                  boolean overwrite, Long operatorId) {
        String name = pkg.frontmatter().name();
        AiSkill existing = skillMapper.selectByName(name);
        if (existing != null && !overwrite) {
            throw new BusinessException(ErrorCode.SKILL_NAME_EXISTS);
        }
        String digest = SkillDigest.compute(pkg);
        if (existing != null) {
            AiSkillVersion edit = versionMapper.selectEditBySkill(existing.getId());
            if (edit != null && digest.equals(edit.getPackageDigest())) {
                return lockTemplate.executeInNewTransaction(existing.getId(), () -> {
                    AiSkill latest = requireSkill(existing.getId());
                    AiSkillVersion currentEdit = versionMapper.selectEditBySkill(existing.getId());
                    if (currentEdit != null && digest.equals(currentEdit.getPackageDigest())) {
                        return new SkillWriteResult(toSkillVO(latest), false, false, pkg.warnings());
                    }
                    StoredPackage stored = storage.store(name, 0, packageFiles(pkg));
                    try {
                        return updateEditFromPackage(existing.getId(), pkg, source, sourcePath, digest, stored,
                                operatorId);
                    } catch (RuntimeException e) {
                        storageCleaner.deleteAfterRollback(stored.resourceId());
                        if (e instanceof DuplicateKeyException) {
                            throw new BusinessException(ErrorCode.DATA_CONFLICT, e);
                        }
                        throw e;
                    }
                });
            }
        }
        StoredPackage stored = storage.store(name, 0, packageFiles(pkg));
        try {
            if (existing == null) {
                return createSkillWithEdit(pkg, source, sourcePath, digest, stored, operatorId);
            }
            return lockTemplate.executeInNewTransaction(existing.getId(), () ->
                    updateEditFromPackage(existing.getId(), pkg, source, sourcePath, digest, stored, operatorId));
        } catch (RuntimeException e) {
            storageCleaner.deleteAfterRollback(stored.resourceId());
            if (e instanceof DuplicateKeyException) {
                throw new BusinessException(ErrorCode.DATA_CONFLICT, e);
            }
            throw e;
        }
    }

    /**
     * 查询技能原始运行时快照，包括已删除记录。
     *
     * @param skillId 技能 ID
     * @return 技能快照；技能不存在时返回 null
     */
    @Override
    public SkillRuntimeSnapshot findSkillRaw(Long skillId) {
        AiSkill skill = skillMapper.selectRawById(skillId);
        if (skill == null) {
            return null;
        }
        return new SkillRuntimeSnapshot(skill.getId(), skill.getName(), skill.getStatus(),
                Integer.valueOf(1).equals(skill.getDeleted()), valueOrZero(skill.getCurrentVersionId()),
                skill.getDescription());
    }

    /**
     * 在当前事务中加锁并读取技能快照，供会话冻结使用。
     *
     * @param skillId 技能 ID
     * @return 技能快照；技能不存在时返回 null
     */
    @Override
    public SkillRuntimeSnapshot lockCurrentPublishedForFreeze(Long skillId) {
        return lockTemplate.executeInCurrentTransaction(skillId, () -> findSkillRaw(skillId));
    }

    /**
     * 按名称查询启用且已发布的技能摘要。
     *
     * @param names 技能名称集合
     * @return 技能摘要列表
     */
    @Override
    public List<SkillPublishedSummary> listEnabledPublishedByNames(Collection<String> names) {
        if (names == null || names.isEmpty()) {
            return List.of();
        }
        List<AiSkill> skills = skillMapper.selectEnabledByNames(names);
        List<Long> versionIds = skills.stream().map(AiSkill::getCurrentVersionId).filter(Objects::nonNull).toList();
        if (versionIds.isEmpty()) {
            return List.of();
        }
        Map<Long, AiSkillVersion> versions = versionMapper.selectByIds(versionIds).stream()
                .collect(java.util.stream.Collectors.toMap(AiSkillVersion::getId, version -> version));
        return skills.stream().map(skill -> {
            AiSkillVersion version = versions.get(skill.getCurrentVersionId());
            if (version == null || version.getPublishStatus() != SkillVersionStatus.PUBLISHED
                    || Integer.valueOf(1).equals(version.getDeleted())) {
                return null;
            }
            return versionConverter.toPublishedSummary(skill, version);
        }).filter(Objects::nonNull).toList();
    }

    /**
     * 查询版本修订号及状态，包括已删除版本。
     *
     * @param versionId 版本 ID
     * @return 版本身份信息；版本不存在时返回 null
     */
    @Override
    public SkillVersionIdentity findVersionRevision(Long versionId) {
        AiSkillVersion version = versionMapper.selectRawById(versionId);
        if (version == null) {
            return null;
        }
        return versionConverter.toVersionIdentity(version);
    }

    /**
     * 加载已发布技能版本的运行时定义。
     *
     * @param versionId 版本 ID
     * @return 技能版本定义
     */
    @Override
    public SkillVersionDefinition loadVersionDefinition(Long versionId) {
        AiSkillVersion version = versionMapper.selectById(versionId);
        if (version == null || version.getPublishStatus() != SkillVersionStatus.PUBLISHED) {
            throw new BusinessException(ErrorCode.SKILL_VERSION_NOT_FOUND);
        }
        AiSkill skill = requireSkill(version.getSkillId());
        return definition(skill, version);
    }

    /**
     * 读取指定已发布版本中的资源文本。
     *
     * @param versionId 版本 ID
     * @param path      资源相对路径
     * @return 资源文本
     */
    @Override
    public String readVersionResource(Long versionId, String path) {
        String normalized = normalizeResourcePath(path);
        AiSkillVersion version = versionMapper.selectById(versionId);
        if (version == null || version.getPublishStatus() != SkillVersionStatus.PUBLISHED) {
            throw new BusinessException(ErrorCode.SKILL_VERSION_NOT_FOUND);
        }
        SkillResourceVO resource = readResource(version, normalized);
        return resource.content();
    }

    private SkillWriteResult createSkillWithEdit(SkillPackage pkg, SkillSourcePayload source, String sourcePath,
                                                  String digest, StoredPackage stored, Long operatorId) {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return transaction.execute(status -> {
                AiSkill skill = converter.toUnpublishedSkill(pkg);
                try {
                    skillMapper.insert(skill);
                } catch (DuplicateKeyException e) {
                    throw new BusinessException(ErrorCode.SKILL_NAME_EXISTS, e);
                }
                AiSkillVersion edit = versionConverter.toNewEdit(skill.getId(), pkg, source, sourcePath, digest, stored, 0L,
                        operatorId, java.time.LocalDateTime.now());
                versionMapper.insert(edit);
                insertFiles(skill.getId(), edit.getId(), pkg.files());
                AiSkill latest = skillMapper.selectDetailById(skill.getId());
                latest.setEditVersionId(edit.getId());
            return new SkillWriteResult(converter.toVO(latest), true, true, pkg.warnings());
        });
    }

    private SkillWriteResult updateEditFromPackage(Long skillId, SkillPackage pkg, SkillSourcePayload source,
                                                   String sourcePath, String digest, StoredPackage stored,
                                                   Long operatorId) {
        AiSkill skill = requireSkill(skillId);
        AiSkillVersion edit = versionMapper.selectEditBySkill(skillId);
        if (edit != null && digest.equals(edit.getPackageDigest())) {
            storageCleaner.requestDelete(stored.resourceId());
            return new SkillWriteResult(toSkillVO(skillMapper.selectDetailById(skillId)), false, false,
                    pkg.warnings());
        }
        Long baseVersionId = edit == null ? valueOrZero(skill.getCurrentVersionId()) : edit.getBaseVersionId();
        if (baseVersionId == null || baseVersionId == 0) {
            baseVersionId = valueOrZero(skill.getCurrentVersionId());
        }
        Long oldResourceId = edit == null ? null : edit.getResourceId();
        if (edit == null) {
            edit = versionConverter.toNewEdit(skillId, pkg, source, sourcePath, digest, stored, baseVersionId,
                    operatorId, java.time.LocalDateTime.now());
            versionMapper.insert(edit);
        } else {
            versionConverter.applyImportedPackage(pkg, source, sourcePath, digest, stored, baseVersionId, operatorId,
                    edit);
            if (versionMapper.updateById(edit) == 0) {
                throw new BusinessException(ErrorCode.DATA_CONFLICT);
            }
        }
        replaceFiles(skillId, edit.getId(), pkg.files());
        if (oldResourceId != null) {
            storageCleaner.requestDelete(oldResourceId);
        }
        AiSkill latest = skillMapper.selectDetailById(skillId);
        latest.setEditVersionId(edit.getId());
        return new SkillWriteResult(converter.toVO(latest), false, true, pkg.warnings());
    }

    private SkillVersionDetailVO replaceEditWithVersion(AiSkill skill, AiSkillVersion edit, AiSkillVersion base,
                                                         Long operatorId) {
        SkillVersionDefinition definition = definition(skill, base);
        Map<String, String> files = new LinkedHashMap<>();
        files.put(ENTRY_FILE, definition.entryContent());
        for (SkillVersionFileVO file : definition.files()) {
            byte[] content = storage.readVerified(base.getResourceId(), file.path(), file.size(), file.sha256());
            files.put(file.path(), new String(content, StandardCharsets.UTF_8));
        }
        StoredPackage stored = storage.store(skill.getName(), 0, files);
        try {
            Long oldResourceId = edit == null ? null : edit.getResourceId();
            java.time.LocalDateTime now = java.time.LocalDateTime.now();
            if (edit == null) {
                edit = versionConverter.toEditFromVersion(skill.getId(), base, stored, operatorId, now);
            } else {
                versionConverter.applyVersionToEdit(base, stored, operatorId, now, edit);
            }
            if (edit.getId() == null) {
                versionMapper.insert(edit);
            } else {
                if (versionMapper.updateById(edit) == 0) {
                    throw new BusinessException(ErrorCode.DATA_CONFLICT);
                }
                fileMapper.deleteByVersionId(edit.getId());
            }
            insertFilesFromDefinition(skill.getId(), edit.getId(), base.getId(), files);
            if (oldResourceId != null) {
                storageCleaner.requestDelete(oldResourceId);
            }
            return toVersionDetail(skill, edit);
        } catch (RuntimeException e) {
            storageCleaner.deleteAfterRollback(stored.resourceId());
            if (e instanceof DuplicateKeyException) {
                throw new BusinessException(ErrorCode.DATA_CONFLICT, e);
            }
            throw e;
        }
    }

    private void insertFilesFromDefinition(Long skillId, Long editId, Long sourceVersionId,
                                           Map<String, String> contents) {
        for (Map.Entry<String, String> entry : contents.entrySet()) {
            if (ENTRY_FILE.equals(entry.getKey())) {
                continue;
            }
            AiSkillFile source = fileMapper.selectByVersionIdAndPath(sourceVersionId, entry.getKey());
            insertFile(skillId, editId, entry.getKey(), entry.getValue(), source == null ? null : source.getSize(),
                    source == null ? null : source.getSha256());
        }
    }

    private AiSkillVersion resolveEnsureBase(AiSkill skill, AiSkillVersion edit, Long baseVersionId) {
        if (baseVersionId != null) {
            AiSkillVersion base = versionMapper.selectActiveByIdAndSkill(baseVersionId, skill.getId());
            if (base == null || base.getPublishStatus() != SkillVersionStatus.PUBLISHED) {
                throw new BusinessException(ErrorCode.SKILL_VERSION_NOT_FOUND);
            }
            return base;
        }
        if (edit != null) {
            AiSkillVersion base = edit.getBaseVersionId() == null || edit.getBaseVersionId() == 0
                    ? null : versionMapper.selectById(edit.getBaseVersionId());
            return base == null ? edit : base;
        }
        AiSkillVersion current = currentVersion(skill);
        if (current == null) {
            throw new BusinessException(ErrorCode.SKILL_VERSION_STATE_INVALID);
        }
        return current;
    }

    private AiSkillVersion resolveBaseVersion(AiSkill skill, AiSkillVersion target, Long baseVersionId) {
        Long id = baseVersionId != null ? baseVersionId : target.getBaseVersionId();
        AiSkillVersion base = id == null || id == 0 ? null
                : versionMapper.selectActiveByIdAndSkill(id, skill.getId());
        if (baseVersionId != null && base == null) {
            throw new BusinessException(ErrorCode.SKILL_VERSION_NOT_FOUND);
        }
        if (base == null) {
            base = currentVersion(skill);
        }
        if (base == null) {
            throw new BusinessException(ErrorCode.SKILL_VERSION_STATE_INVALID);
        }
        return base;
    }

    private SkillVersionDetailVO toVersionDetail(AiSkill skill, AiSkillVersion version) {
        SkillVersionDefinition definition = definition(skill, version);
        Map<Long, Long> counts = activeSessionCounts(List.of(version));
        AiSkillVersion base = version.getBaseVersionId() == null || version.getBaseVersionId() == 0
                ? null : versionMapper.selectRawById(version.getBaseVersionId());
        return versionConverter.toVersionDetailVO(skill, version, definition,
                counts.getOrDefault(version.getId(), 0L), base == null ? 0 : base.getRevision());
    }

    private SkillVersionDefinition definition(AiSkill skill, AiSkillVersion version) {
        List<SkillVersionFileVO> files = fileMapper.selectByVersionId(version.getId()).stream()
                .map(versionConverter::toVersionFileVO)
                .toList();
        return versionConverter.toVersionDefinition(skill, version, metadataCodec.decode(version.getMetadataSnapshot()),
                readEntry(version), files);
    }

    private SkillResourceVO readResource(AiSkillVersion version, String path) {
        String normalized = normalizeResourcePath(path);
        AiSkillFile file = fileMapper.selectByVersionIdAndPath(version.getId(), normalized);
        if (file == null) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, normalized);
        }
        byte[] content = storage.readVerified(version.getResourceId(), normalized, file.getSize(), file.getSha256());
        return new SkillResourceVO(normalized, new String(content, StandardCharsets.UTF_8), content.length);
    }

    private String readEntry(AiSkillVersion version) {
        byte[] bytes = storage.readVerified(version.getResourceId(), ENTRY_FILE, version.getEntrySize(),
                version.getEntrySha256());
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private Map<Long, Long> activeSessionCounts(List<AiSkillVersion> versions) {
        List<Long> ids = versions.stream()
                .filter(version -> version.getPublishStatus() == SkillVersionStatus.PUBLISHED)
                .map(AiSkillVersion::getId).toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return skillPinQuery.countActivePinnedSessionsByVersions(ids);
    }

    private Map<Long, AiSkillVersion> baseVersions(List<AiSkillVersion> versions) {
        List<Long> ids = versions.stream().map(AiSkillVersion::getBaseVersionId)
                .filter(id -> id != null && id > 0).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, AiSkillVersion> result = new HashMap<>();
        versionMapper.selectRawByIds(ids).forEach(version -> result.put(version.getId(), version));
        return result;
    }

    private AiSkill requireSkill(Long skillId) {
        AiSkill skill = skillId == null ? null : skillMapper.selectDetailById(skillId);
        if (skill == null) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, skillId);
        }
        return skill;
    }

    private AiSkillVersion requireVersion(Long skillId, Long versionId) {
        AiSkillVersion version = versionMapper.selectActiveByIdAndSkill(versionId, skillId);
        if (version == null) {
            throw new BusinessException(ErrorCode.SKILL_VERSION_NOT_FOUND);
        }
        return version;
    }

    private AiSkillVersion currentVersion(AiSkill skill) {
        Long versionId = skill.getCurrentVersionId();
        if (versionId == null || versionId == 0) {
            return null;
        }
        AiSkillVersion version = versionMapper.selectById(versionId);
        return version != null && version.getPublishStatus() == SkillVersionStatus.PUBLISHED ? version : null;
    }

    private static SkillVersionStatus statusOf(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        SkillVersionStatus parsed = SkillVersionStatus.ofCode(status.trim());
        if (parsed == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "status");
        }
        return parsed;
    }

    private static boolean sameContent(AiSkillVersion first, AiSkillVersion second) {
        return Objects.equals(first.getPackageDigest(), second.getPackageDigest())
                && Objects.equals(first.getDescriptionSnapshot(), second.getDescriptionSnapshot())
                && Objects.equals(first.getWhenToUseSnapshot(), second.getWhenToUseSnapshot())
                && Objects.equals(first.getMetadataSnapshot(), second.getMetadataSnapshot());
    }

    private static String normalizeResourcePath(String path) {
        String normalized = path == null ? "" : path.startsWith("/") ? path.substring(1) : path;
        try {
            return ArchivePaths.requireSafeEntryPath(normalized, MAX_RESOURCE_PATH_LENGTH);
        } catch (ArchiveException e) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, e, path == null ? "" : path);
        }
    }

    private static Long valueOrZero(Long value) {
        return value == null ? 0L : value;
    }

    private static Map<String, String> packageFiles(SkillPackage pkg) {
        Map<String, String> files = new LinkedHashMap<>();
        files.put(ENTRY_FILE, pkg.content());
        pkg.files().stream().sorted(Comparator.comparing(SkillFileContent::path))
                .forEach(file -> files.put(file.path(), file.content()));
        return files;
    }

    private void insertFiles(Long skillId, Long versionId, List<SkillFileContent> files) {
        for (SkillFileContent file : files) {
            insertFile(skillId, versionId, file.path(), file.content(), file.size(), SkillDigest.sha256(file.content()));
        }
    }

    private void replaceFiles(Long skillId, Long versionId, List<SkillFileContent> files) {
        fileMapper.deleteByVersionId(versionId);
        insertFiles(skillId, versionId, files);
    }

    private void insertFile(Long skillId, Long versionId, String path, String content, Integer size, String sha256) {
        AiSkillFile row = versionConverter.toSkillFile(skillId, versionId, path,
                size == null ? content.getBytes(StandardCharsets.UTF_8).length : size,
                sha256 == null ? SkillDigest.sha256(content) : sha256);
        fileMapper.insert(row);
    }

    private SkillVO toSkillVO(AiSkill skill) {
        Long editVersionId = versionMapper.selectEditVersionIds(List.of(skill.getId()))
                .getOrDefault(skill.getId(), 0L);
        skill.setEditVersionId(editVersionId);
        return converter.toVO(skill);
    }
}
