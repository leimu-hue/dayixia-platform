package com.dayixia.ai.skill.service;

import com.dayixia.ai.skill.converter.SkillConverter;
import com.dayixia.ai.skill.domain.*;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.ai.skill.entity.AiSkillFile;
import com.dayixia.ai.skill.importer.SkillPackageReader;
import com.dayixia.ai.skill.mapper.AiSkillFileMapper;
import com.dayixia.ai.skill.mapper.AiSkillMapper;
import com.dayixia.ai.skill.storage.ResourceSkillStorage;
import com.dayixia.ai.skill.support.SkillDigest;
import com.dayixia.ai.skill.support.SkillStorageCleaner;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * 技能包写入：生成新的不可变资源版本，索引更新与旧资源清理登记在同一事务提交。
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
    private final ResourceSkillStorage storage;
    private final SkillStorageCleaner storageCleaner;
    private final SkillConverter converter;
    private final TransactionTemplate transactionTemplate;

    private static void applyPackageFields(AiSkill skill, SkillPackage pkg, String digest, String entryText,
                                           StoredPackage stored, int revision) {
        skill.setDescription(pkg.frontmatter().description());
        skill.setWhenToUse(pkg.frontmatter().whenToUse());
        skill.setMetadata(pkg.frontmatter().metadataJson());
        skill.setPackageDigest(digest);
        skill.setResourceId(stored.resourceId());
        skill.setEntrySize(entryText.getBytes(StandardCharsets.UTF_8).length);
        skill.setEntrySha256(SkillDigest.sha256(entryText));
        skill.setFileCount(stored.fileCount());
        skill.setTotalSize(stored.totalSize());
        skill.setRevision(revision);
    }

    private static void applySourceFields(AiSkill skill, SkillSourcePayload source, String sourcePath) {
        skill.setSourceType(source.sourceType());
        skill.setSourceUrl(source.sourceUrl());
        skill.setSourceRef(source.sourceRef());
        skill.setSourcePath(sourcePath == null ? "" : sourcePath);
    }

    private static Map<String, String> toFiles(String entryText, List<SkillFileContent> files) {
        Map<String, String> map = new LinkedHashMap<>();
        map.put(ENTRY_FILE, entryText);
        List<SkillFileContent> sorted = new ArrayList<>(files);
        sorted.sort(Comparator.comparing(SkillFileContent::path));
        for (SkillFileContent file : sorted) {
            map.put(file.path(), file.content());
        }
        return map;
    }

    /**
     * 写入一个技能包。
     *
     * @param pkg        解析后的技能包
     * @param source     来源元数据（来源类型、地址、版本标识；批次扫描根不写入正式记录）
     * @param sourcePath 该技能在来源内的完整目录，原样写入 {@code ai_skill.source_path}，供重新同步定位
     * @param overwrite  同名技能已存在时是否覆盖
     * @return 单项写入结果（新建 / 覆盖 / 无变化 + 警告）
     * @throws BusinessException 名称冲突、技能不存在或文件写入失败
     */
    public SkillWriteResult write(SkillPackage pkg, SkillSourcePayload source, String sourcePath,
                                  boolean overwrite) {
        SkillFrontmatter frontmatter = pkg.frontmatter();
        String name = frontmatter.name();
        AiSkill existing = skillMapper.selectByName(name);
        if (existing != null && !overwrite) {
            throw new BusinessException(ErrorCode.SKILL_NAME_EXISTS);
        }
        String digest = SkillDigest.compute(pkg);
        if (existing != null && digest.equals(existing.getPackageDigest())) {
            return transactionTemplate.execute(status -> syncEditableFields(existing, pkg));
        }
        int revision = existing == null ? 1 : existing.getRevision() + 1;
        String entryText = pkg.content();
        StoredPackage stored = storage.store(name, revision, toFiles(entryText, pkg.files()));
        try {
            return transactionTemplate.execute(status -> persistPackage(pkg, source, sourcePath, digest, entryText,
                    stored, revision, existing));
        } catch (RuntimeException e) {
            storageCleaner.deleteAfterRollback(stored.resourceId());
            throw e;
        }
    }

    private SkillWriteResult persistPackage(SkillPackage pkg, SkillSourcePayload source, String sourcePath,
                                            String digest, String entryText, StoredPackage stored, int revision,
                                            AiSkill existing) {
        Long skillId;
        if (existing == null) {
            skillId = insertSkill(pkg, source, sourcePath, digest, entryText, stored, revision);
        } else {
            skillId = replaceSkill(existing, pkg, source, sourcePath, digest, entryText, stored, revision);
        }
        replaceFiles(skillId, pkg.files());
        if (existing != null) {
            storageCleaner.requestDelete(existing.getResourceId());
        }
        AiSkill latest = skillMapper.selectDetailById(skillId);
        log.info("Skill written name={} created={} revision={} files={} bytes={}", pkg.frontmatter().name(),
                existing == null, revision, stored.fileCount(), stored.totalSize());
        return new SkillWriteResult(converter.toVO(latest), existing == null, true, pkg.warnings());
    }

    private SkillWriteResult syncEditableFields(AiSkill existing, SkillPackage pkg) {
        AiSkill patch = new AiSkill();
        patch.setId(existing.getId());
        patch.setDescription(pkg.frontmatter().description());
        patch.setWhenToUse(pkg.frontmatter().whenToUse());
        patch.setMetadata(pkg.frontmatter().metadataJson());
        skillMapper.updateById(patch);
        AiSkill latest = skillMapper.selectDetailById(existing.getId());
        log.info("Skill unchanged name={} revision={}", existing.getName(), existing.getRevision());
        return new SkillWriteResult(converter.toVO(latest), false, false, pkg.warnings());
    }

    private Long insertSkill(SkillPackage pkg, SkillSourcePayload source, String sourcePath, String digest,
                             String entryText, StoredPackage stored, int revision) {
        AiSkill skill = new AiSkill();
        skill.setName(pkg.frontmatter().name());
        applyPackageFields(skill, pkg, digest, entryText, stored, revision);
        applySourceFields(skill, source, sourcePath);
        skill.setStatus(EnabledStatus.ENABLED);
        skill.setSort(DEFAULT_SORT);
        try {
            skillMapper.insert(skill);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ErrorCode.SKILL_NAME_EXISTS, e);
        }
        return skill.getId();
    }

    private Long replaceSkill(AiSkill existing, SkillPackage pkg, SkillSourcePayload source, String sourcePath,
                              String digest, String entryText, StoredPackage stored, int revision) {
        AiSkill patch = new AiSkill();
        patch.setId(existing.getId());
        applyPackageFields(patch, pkg, digest, entryText, stored, revision);
        applySourceFields(patch, source, sourcePath);
        try {
            if (skillMapper.updatePackageIfRevisionMatches(patch, existing.getRevision()) == 0) {
                throw new BusinessException(ErrorCode.DATA_CONFLICT);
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

}
