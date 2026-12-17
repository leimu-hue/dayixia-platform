package com.dayixia.ai.skill.service;

import com.dayixia.ai.skill.api.model.SkillResyncResultVO;
import com.dayixia.ai.skill.domain.SkillPackage;
import com.dayixia.ai.skill.domain.SkillWriteResult;
import com.dayixia.ai.skill.converter.SkillVersionConverter;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.ai.skill.entity.AiSkillVersion;
import com.dayixia.ai.skill.importer.SkillPackageReader;
import com.dayixia.ai.skill.importer.source.SkillSourceStrategy;
import com.dayixia.ai.skill.importer.source.SkillSourceStrategyRegistry;
import com.dayixia.ai.skill.mapper.AiSkillMapper;
import com.dayixia.ai.skill.mapper.AiSkillVersionMapper;
import com.dayixia.ai.skill.staging.service.SkillStagingService;
import com.dayixia.ai.skill.staging.domain.StagedSource;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.OperatorProvider;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 重新同步编排：按单个技能记录重新取源，复用暂存管线与新解析口径。
 *
 * <p>一次只同步一个技能，不提供批量入口；取源与解析失败保留旧版本。导入不再经本服务，
 * 导入统一走「准备 → 勾选 → 提交」。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SkillImportService {

    private final SkillSourceStrategyRegistry strategyRegistry;
    private final SkillStagingService stagingService;
    private final SkillPackageReader packageReader;
    private final SkillPackageWriter packageWriter;
    private final SkillVersionConverter versionConverter;
    private final AiSkillMapper skillMapper;
    private final AiSkillVersionMapper versionMapper;
    private final OperatorProvider operatorProvider;

    /**
     * 按库内来源信息重新同步单个技能。
     *
     * @param id 技能 ID
     * @return 同步专用结果；摘要相同返回 changed = false
     * @throws BusinessException 技能不存在、来源不支持同步、无法定位唯一技能或同步内容改名
     */
    public SkillResyncResultVO resync(Long id) {
        AiSkill skill = skillMapper.selectDetailById(id);
        if (skill == null) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, id);
        }
        if (skill.getCurrentVersionId() == null || skill.getCurrentVersionId() == 0) {
            AiSkillVersion edit = versionMapper.selectEditBySkill(id);
            if (edit != null) {
                versionConverter.applyVersionSource(edit, skill);
            }
        }
        if (!skill.isResyncable()) {
            throw new BusinessException(ErrorCode.SKILL_SOURCE_NOT_SYNCABLE);
        }
        SkillSourceStrategy strategy = strategyRegistry.get(skill.getSourceType());
        if (!strategy.supportsResync()) {
            throw new BusinessException(ErrorCode.SKILL_SOURCE_NOT_SYNCABLE);
        }
        StagedSource staged = stagingService.stageResync(skill, operatorProvider.currentUserId());
        try {
            SkillPackage pkg = packageReader.read(staged.packageResourceId(), skill.getSourcePath());
            if (!pkg.frontmatter().name().equals(skill.getName())) {
                throw new BusinessException(ErrorCode.SKILL_RESYNC_NAME_MISMATCH);
            }
            SkillWriteResult result = packageWriter.write(pkg, staged.source(), skill.getSourcePath(), true,
                    operatorProvider.currentUserId());
            log.info("Skill resynced name={} changed={} revision={}", skill.getName(), result.changed(),
                    result.skill() == null ? null : result.skill().revision());
            return new SkillResyncResultVO(result.skill(), result.changed(), result.warnings());
        } finally {
            // 同步结束即回收一次性批次，不保留暂存内容
            stagingService.discardResync(staged.batchId());
        }
    }
}
