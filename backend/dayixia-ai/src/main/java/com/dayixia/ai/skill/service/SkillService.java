package com.dayixia.ai.skill.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.dayixia.ai.skill.api.SkillReferenceChecker;
import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.api.model.*;
import com.dayixia.ai.skill.converter.SkillConverter;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.ai.skill.entity.AiSkillFile;
import com.dayixia.ai.skill.importer.SkillPackageReader;
import com.dayixia.ai.skill.mapper.AiSkillFileMapper;
import com.dayixia.ai.skill.mapper.AiSkillMapper;
import com.dayixia.ai.skill.storage.ResourceSkillStorage;
import com.dayixia.ai.skill.support.SkillStorageCleaner;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.PageParams;
import com.dayixia.common.PageResult;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 技能管理服务：分页、详情、资源预览、元数据编辑、启停与删除。
 *
 * <p>名称、正文、资源与来源不可通过编辑接口修改，只能重新导入或同步；
 * 删除为逻辑删除，资源索引行在同一事务内物理删除，资源清理由通用队列异步执行。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SkillService {

    private final AiSkillMapper skillMapper;
    private final AiSkillFileMapper fileMapper;
    private final SkillConverter converter;
    private final ResourceSkillStorage storage;
    private final SkillStorageCleaner storageCleaner;
    private final SkillReferenceChecker skillReferenceChecker;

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

    /**
     * 分页查询技能摘要。
     *
     * @param query 查询条件（分页口径见 {@link PageParams#normalize(Integer, Integer)}）
     * @return 分页结果
     */
    @Transactional(readOnly = true)
    public PageResult<SkillVO> page(SkillPageQuery query) {
        PageParams params = PageParams.normalize(query.page(), query.size());
        IPage<AiSkill> result = skillMapper.selectPageByCondition(new Page<>(params.page(), params.size()),
                query.keyword(), EnabledStatus.ofCodeOrThrow(query.status(), "status"),
                sourceTypeOf(query.sourceType()));
        List<SkillVO> list = result.getRecords().stream().map(converter::toVO).toList();
        return new PageResult<>(result.getTotal(), params.page(), params.size(), list);
    }

    /**
     * 查询技能详情：元数据、指令正文与资源清单。
     *
     * @param id 技能 ID
     * @return 技能详情
     * @throws BusinessException 技能不存在或文件读取失败
     */
    @Transactional(readOnly = true)
    public SkillDetailVO detail(Long id) {
        AiSkill skill = requireSkill(id);
        List<AiSkillFile> files = fileMapper.selectBySkillId(id);
        return converter.toDetailVO(skill, readEntry(skill), files);
    }

    /**
     * 预览技能文本资源。
     *
     * @param id   技能 ID
     * @param path 资源相对路径
     * @return 资源文本
     * @throws BusinessException 技能或资源不存在、文件校验失败
     */
    @Transactional(readOnly = true)
    public SkillResourceVO readResource(Long id, String path) {
        AiSkill skill = requireSkill(id);
        String rawPath = path == null ? "" : path.trim();
        String relativePath = rawPath.startsWith("/") ? rawPath.substring(1) : rawPath;
        AiSkillFile matched = fileMapper.selectBySkillId(id).stream()
                .filter(file -> file.getPath().equals(relativePath))
                .findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.SKILL_NOT_FOUND, relativePath));
        byte[] bytes = storage.readVerified(skill.getResourceId(), relativePath,
                matched.getSize(), matched.getSha256());
        return new SkillResourceVO(relativePath, new String(bytes, StandardCharsets.UTF_8), bytes.length);
    }

    /**
     * 编辑描述、使用提示与排序值。
     *
     * @param id      技能 ID
     * @param request 编辑入参，null 字段表示不修改
     * @return 更新后的技能摘要
     * @throws BusinessException 技能不存在
     */
    @Transactional
    public SkillVO update(Long id, SkillUpdateRequest request) {
        AiSkill existing = requireSkill(id);
        AiSkill patch = new AiSkill();
        patch.setId(existing.getId());
        patch.setDescription(request.description());
        patch.setWhenToUse(request.whenToUse());
        patch.setSort(request.sort());
        if (skillMapper.updateById(patch) == 0) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, id);
        }
        AiSkill latest = requireSkill(id);
        log.info("Skill metadata updated skillId={}", id);
        return converter.toVO(latest);
    }

    /**
     * 启用 / 停用技能；被未删除智能体挂载时不允许停用。
     *
     * @param id     技能 ID
     * @param status 目标状态：0 停用 / 1 启用
     * @throws BusinessException 状态非法 / 技能不存在 / 技能已被智能体挂载
     */
    @Transactional
    public void changeStatus(Long id, Integer status) {
        EnabledStatus target = EnabledStatus.ofCodeOrThrow(status, "status");
        if (target == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "status");
        }
        skillMapper.lockById(id);
        requireSkill(id);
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
        log.info("Skill status updated skillId={} status={}", id, target.code());
    }

    /**
     * 逻辑删除技能；被未删除智能体挂载时不允许删除；资源索引行同事务物理删除并登记异步资源清理。
     *
     * @param id 技能 ID
     * @throws BusinessException 技能不存在 / 技能已被智能体挂载
     */
    @Transactional
    public void delete(Long id) {
        skillMapper.lockById(id);
        AiSkill skill = requireSkill(id);
        if (skillReferenceChecker.countBySkillId(id) > 0) {
            log.info("Skill delete rejected, mounted by agent skillId={}", id);
            throw new BusinessException(ErrorCode.SKILL_IN_USE_BY_AGENT);
        }
        if (skillMapper.deleteById(id) == 0) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, id);
        }
        fileMapper.deleteBySkillId(id);
        storageCleaner.requestDelete(skill.getResourceId());
        log.info("Skill deleted skillId={} name={}", id, skill.getName());
    }

    private String readEntry(AiSkill skill) {
        byte[] bytes = storage.readVerified(skill.getResourceId(), SkillPackageReader.ENTRY_FILE,
                skill.getEntrySize(), skill.getEntrySha256());
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private AiSkill requireSkill(Long id) {
        AiSkill skill = id == null ? null : skillMapper.selectDetailById(id);
        if (skill == null) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, id);
        }
        return skill;
    }
}
