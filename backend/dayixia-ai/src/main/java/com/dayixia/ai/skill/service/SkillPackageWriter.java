package com.dayixia.ai.skill.service;

import com.dayixia.ai.skill.api.model.SkillImportResultVO;
import com.dayixia.ai.skill.converter.SkillConverter;
import com.dayixia.ai.skill.domain.*;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.ai.skill.entity.AiSkillFile;
import com.dayixia.ai.skill.importer.SkillPackageReader;
import com.dayixia.ai.skill.mapper.AiSkillFileMapper;
import com.dayixia.ai.skill.mapper.AiSkillMapper;
import com.dayixia.ai.skill.storage.SkillStorage;
import com.dayixia.ai.skill.support.SkillDigest;
import com.dayixia.ai.skill.support.SkillStorageCleaner;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 技能包写入：文件先落盘，索引在事务内写入，提交后清理旧目录。
 *
 * <p>同名冲突由数据库唯一约束兜底（{@code uk_ai_skill_active_name}），服务层不依赖「先查后插」；
 * 摘要相同不写文件、不写索引、不升版本，只同步描述、使用提示与 metadata。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SkillPackageWriter {

    /**
     * 入口文件名。
     */
    private static final String ENTRY_FILE = SkillPackageReader.ENTRY_FILE;
    /**
     * 新建技能的默认排序值。
     */
    private static final int DEFAULT_SORT = 0;

    private final AiSkillMapper skillMapper;
    private final AiSkillFileMapper fileMapper;
    private final SkillStorage storage;
    private final SkillStorageCleaner storageCleaner;
    private final SkillConverter converter;

    private static void applyPackageFields(AiSkill skill, SkillPackage pkg, String digest, byte[] entryBytes,
                                           StoredPackage stored, int revision) {
        skill.setDescription(pkg.frontmatter().description());
        skill.setWhenToUse(pkg.frontmatter().whenToUse());
        skill.setMetadata(pkg.frontmatter().metadataJson());
        skill.setPackageDigest(digest);
        skill.setStorageKey(stored.storageKey());
        skill.setEntrySize(entryBytes.length);
        skill.setEntrySha256(SkillDigest.sha256(entryBytes));
        skill.setFileCount(stored.fileCount());
        skill.setTotalSize(stored.totalSize());
        skill.setRevision(revision);
    }

    private static void applySourceFields(AiSkill skill, SkillSourcePayload source) {
        skill.setSourceType(source.sourceType());
        skill.setSourceUrl(source.sourceUrl() == null ? "" : source.sourceUrl());
        skill.setSourceRef(source.sourceRef() == null ? "" : source.sourceRef());
        skill.setSourcePath(source.sourcePath() == null ? "" : source.sourcePath());
    }

    private static Map<String, byte[]> toFiles(byte[] entryBytes, List<SkillFileContent> files) {
        Map<String, byte[]> map = new LinkedHashMap<>();
        map.put(ENTRY_FILE, entryBytes);
        List<SkillFileContent> sorted = new ArrayList<>(files);
        sorted.sort((left, right) -> left.path().compareTo(right.path()));
        for (SkillFileContent file : sorted) {
            map.put(file.path(), file.content());
        }
        return map;
    }

    /**
     * 写入一个技能包。
     *
     * @param pkg       解析后的技能包
     * @param source    取源结果（来源类型、地址、ref、子路径）
     * @param overwrite 同名技能已存在时是否覆盖
     * @return 导入结果（新建 / 覆盖 / 无变化 + 警告）
     * @throws BusinessException 名称冲突、技能不存在或文件写入失败
     */
    @Transactional
    public SkillImportResultVO write(SkillPackage pkg, SkillSourcePayload source, boolean overwrite) {
        SkillFrontmatter frontmatter = pkg.frontmatter();
        String name = frontmatter.name();
        AiSkill existing = skillMapper.selectByName(name);
        if (existing != null && !overwrite) {
            throw new BusinessException(ErrorCode.SKILL_NAME_EXISTS);
        }
        String digest = SkillDigest.compute(pkg);
        if (existing != null && digest.equals(existing.getPackageDigest())) {
            return syncEditableFields(existing, pkg);
        }
        int revision = existing == null ? 1 : existing.getRevision() + 1;
        byte[] entryBytes = pkg.content().getBytes(StandardCharsets.UTF_8);
        StoredPackage stored = storage.store(name, revision, toFiles(entryBytes, pkg.files()));
        try {
            Long skillId;
            if (existing == null) {
                skillId = insertSkill(pkg, source, digest, entryBytes, stored, revision);
            } else {
                skillId = replaceSkill(existing, pkg, source, digest, entryBytes, stored, revision);
            }
            replaceFiles(skillId, pkg.files());
            if (existing != null) {
                storageCleaner.deleteAfterCommit(existing.getStorageKey());
            }
            AiSkill latest = skillMapper.selectDetailById(skillId);
            log.info("Skill written name={} created={} revision={} files={} bytes={}", name, existing == null,
                    revision, stored.fileCount(), stored.totalSize());
            return new SkillImportResultVO(converter.toVO(latest), existing == null, true, false, List.of(),
                    pkg.warnings());
        } catch (RuntimeException e) {
            deleteStoredQuietly(stored.storageKey());
            throw e;
        }
    }

    private SkillImportResultVO syncEditableFields(AiSkill existing, SkillPackage pkg) {
        AiSkill patch = new AiSkill();
        patch.setId(existing.getId());
        patch.setDescription(pkg.frontmatter().description());
        patch.setWhenToUse(pkg.frontmatter().whenToUse());
        patch.setMetadata(pkg.frontmatter().metadataJson());
        skillMapper.updateById(patch);
        AiSkill latest = skillMapper.selectDetailById(existing.getId());
        log.info("Skill unchanged name={} revision={}", existing.getName(), existing.getRevision());
        return new SkillImportResultVO(converter.toVO(latest), false, false, false, List.of(), pkg.warnings());
    }

    private Long insertSkill(SkillPackage pkg, SkillSourcePayload source, String digest, byte[] entryBytes,
                             StoredPackage stored, int revision) {
        AiSkill skill = new AiSkill();
        skill.setName(pkg.frontmatter().name());
        applyPackageFields(skill, pkg, digest, entryBytes, stored, revision);
        applySourceFields(skill, source);
        skill.setStatus(EnabledStatus.ENABLED);
        skill.setSort(DEFAULT_SORT);
        try {
            skillMapper.insert(skill);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ErrorCode.SKILL_NAME_EXISTS, e);
        }
        return skill.getId();
    }

    private Long replaceSkill(AiSkill existing, SkillPackage pkg, SkillSourcePayload source, String digest,
                              byte[] entryBytes, StoredPackage stored, int revision) {
        AiSkill patch = new AiSkill();
        patch.setId(existing.getId());
        applyPackageFields(patch, pkg, digest, entryBytes, stored, revision);
        applySourceFields(patch, source);
        try {
            if (skillMapper.updateById(patch) == 0) {
                throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, existing.getId());
            }
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ErrorCode.SKILL_NAME_EXISTS, e);
        }
        return existing.getId();
    }

    private void replaceFiles(Long skillId, List<SkillFileContent> files) {
        fileMapper.deleteBySkillId(skillId);
        for (SkillFileContent file : files) {
            AiSkillFile row = new AiSkillFile();
            row.setSkillId(skillId);
            row.setPath(file.path());
            row.setSize(file.size());
            row.setSha256(SkillDigest.sha256(file.content()));
            row.setDeleted(0);
            fileMapper.insert(row);
        }
    }

    private void deleteStoredQuietly(String storageKey) {
        try {
            storage.delete(storageKey);
        } catch (RuntimeException e) {
            log.warn("Failed to clean up skill storage dir storageKey={}", storageKey, e);
        }
    }
}
