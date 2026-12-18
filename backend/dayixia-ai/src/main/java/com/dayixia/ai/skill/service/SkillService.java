package com.dayixia.ai.skill.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.dayixia.ai.skill.api.SkillReferenceChecker;
import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.api.enums.SkillVersionStatus;
import com.dayixia.ai.skill.api.event.SkillDeletedEvent;
import com.dayixia.ai.skill.api.event.SkillDisabledEvent;
import com.dayixia.ai.skill.api.model.SkillDetailVO;
import com.dayixia.ai.skill.api.model.SkillPageQuery;
import com.dayixia.ai.skill.api.model.SkillResourceVO;
import com.dayixia.ai.skill.api.model.SkillVO;
import com.dayixia.ai.skill.converter.SkillConverter;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.ai.skill.entity.AiSkillFile;
import com.dayixia.ai.skill.entity.AiSkillVersion;
import com.dayixia.ai.skill.impl.SkillVersionService;
import com.dayixia.ai.skill.mapper.AiSkillFileMapper;
import com.dayixia.ai.skill.mapper.AiSkillMapper;
import com.dayixia.ai.skill.mapper.AiSkillVersionMapper;
import com.dayixia.ai.skill.support.SkillLockTemplate;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.PageParams;
import com.dayixia.common.PageResult;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class SkillService {

    private final AiSkillMapper skillMapper;
    private final AiSkillFileMapper fileMapper;
    private final AiSkillVersionMapper versionMapper;
    private final SkillConverter converter;
    private final SkillReferenceChecker skillReferenceChecker;
    private final SkillVersionService versionService;
    private final SkillLockTemplate lockTemplate;
    private final ApplicationEventPublisher eventPublisher;

    private static SkillSourceType sourceTypeOf(String sourceType) {
        if (sourceType == null || sourceType.isBlank()) {
            return null;
        }
        SkillSourceType parsed = SkillSourceType.ofCode(sourceType.trim());
        if (parsed == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "sourceType");
        }
        return parsed;
    }

    @Transactional(readOnly = true)
    public PageResult<SkillVO> page(SkillPageQuery query) {
        PageParams params = PageParams.normalize(query.page(), query.size());
        IPage<AiSkill> result = skillMapper.selectPageByCondition(new Page<>(params.page(), params.size()),
                query.keyword(), EnabledStatus.ofCodeOrThrow(query.status(), "status"),
                sourceTypeOf(query.sourceType()));
        List<AiSkill> skills = result.getRecords();
        Map<Long, AiSkillVersion> editVersions = versionMapper.selectEditVersionsBySkillIds(
                skills.stream().map(AiSkill::getId).toList());
        List<SkillVO> list = skills.stream().map(skill -> {
            AiSkillVersion editVersion = editVersions.get(skill.getId());
            skill.setEditVersionId(editVersion == null ? 0L : editVersion.getId());
            applyEditSummaryIfUnpublished(skill, editVersion);
            return converter.toVO(skill);
        }).toList();
        return new PageResult<>(result.getTotal(), params.page(), params.size(), list);
    }

    @Transactional(readOnly = true)
    public SkillDetailVO detail(Long id) {
        AiSkill skill = requireSkill(id);
        AiSkillVersion edit = versionMapper.selectEditVersionsBySkillIds(List.of(id)).get(id);
        skill.setEditVersionId(edit == null ? 0L : edit.getId());
        applyEditSummaryIfUnpublished(skill, edit);
        AiSkillVersion current = currentVersion(skill);
        if (current == null) {
            return converter.toDetailVO(skill, "", List.of());
        }
        List<AiSkillFile> files = fileMapper.selectByVersionId(current.getId());
        String content = versionService.readVersionEntry(id, current.getId());
        return converter.toDetailVO(skill, content, files);
    }

    @Transactional(readOnly = true)
    public SkillResourceVO readResource(Long id, String path) {
        AiSkill skill = requireSkill(id);
        AiSkillVersion current = currentVersion(skill);
        if (current == null) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, path == null ? "" : path);
        }
        return versionService.readVersionResource(id, current.getId(), path);
    }

    public void changeStatus(Long id, Integer status) {
        EnabledStatus target = EnabledStatus.ofCodeOrThrow(status, "status");
        if (target == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "status");
        }
        lockTemplate.executeInNewTransaction(id, () -> {
            AiSkill skill = requireSkill(id);
            if (!target.isEnabled() && skillReferenceChecker.countBySkillId(id) > 0) {
                log.info("Skill disable rejected, mounted by agent skillId={}", id);
                throw new BusinessException(ErrorCode.SKILL_IN_USE_BY_AGENT);
            }
            AiSkill patch = new AiSkill();
            patch.setId(id);
            patch.setStatus(target);
            if (skillMapper.updateById(patch) == 0) {
                throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, id);
            }
            if (!target.isEnabled()) {
                eventPublisher.publishEvent(new SkillDisabledEvent(id, skill.getName()));
            }
            log.info("Skill status updated skillId={} status={}", id, target.code());
        });
    }

    public void delete(Long id) {
        lockTemplate.executeInNewTransaction(id, () -> {
            AiSkill skill = requireSkill(id);
            if (skillReferenceChecker.countBySkillId(id) > 0) {
                log.info("Skill delete rejected, mounted by agent skillId={}", id);
                throw new BusinessException(ErrorCode.SKILL_IN_USE_BY_AGENT);
            }
            if (skillMapper.deleteById(id) == 0) {
                throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, id);
            }
            versionService.cleanupAllVersions(id);
            eventPublisher.publishEvent(new SkillDeletedEvent(id, skill.getName()));
            log.info("Skill deleted skillId={} name={}", id, skill.getName());
        });
    }

    private AiSkill requireSkill(Long id) {
        AiSkill skill = id == null ? null : skillMapper.selectDetailById(id);
        if (skill == null) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, id);
        }
        return skill;
    }

    private AiSkillVersion currentVersion(AiSkill skill) {
        Long versionId = skill.getCurrentVersionId();
        if (versionId == null || versionId == 0) {
            return null;
        }
        AiSkillVersion version = versionMapper.selectById(versionId);
        return version != null && version.getPublishStatus() == SkillVersionStatus.PUBLISHED ? version : null;
    }

    /**
     * 未发布技能没有当前快照，资源统计回退到编辑版本草稿；只改内存出参，不写当前快照列。
     */
    private static void applyEditSummaryIfUnpublished(AiSkill skill, AiSkillVersion edit) {
        Long currentVersionId = skill.getCurrentVersionId();
        if (edit == null || (currentVersionId != null && currentVersionId != 0)) {
            return;
        }
        skill.setFileCount(edit.getFileCount());
        skill.setTotalSize(edit.getTotalSize());
    }
}
