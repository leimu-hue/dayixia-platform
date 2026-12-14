package com.dayixia.ai.skill.impl;

import com.dayixia.ai.skill.api.SkillAvailabilityChecker;
import com.dayixia.ai.skill.api.SkillCatalog;
import com.dayixia.ai.skill.api.model.SkillAvailability;
import com.dayixia.ai.skill.api.model.SkillCatalogItemVO;
import com.dayixia.ai.skill.converter.SkillConverter;
import com.dayixia.ai.skill.domain.SkillDefinition;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.ai.skill.entity.AiSkillFile;
import com.dayixia.ai.skill.importer.SkillPackageReader;
import com.dayixia.ai.skill.mapper.AiSkillFileMapper;
import com.dayixia.ai.skill.mapper.AiSkillMapper;
import com.dayixia.ai.skill.service.SkillContentRenderer;
import com.dayixia.ai.skill.storage.ResourceSkillStorage;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.*;

import java.util.regex.Pattern;

/**
 * 技能运行契约与可用性查询实现：目录、按名称加载、资源读取、显式点名注入与引用锁。
 *
 * <p>挂载集合由智能体模块传入，本类只做「已挂载 + 已启用 + 未删除」校验；
 * 不缓存正文，覆盖导入后下一次读取立即生效。
 */
@Service
@RequiredArgsConstructor
public class SkillCatalogService implements SkillCatalog, SkillAvailabilityChecker {

    /**
     * 技能名称格式：小写 kebab-case。
     */
    private static final Pattern NAME_PATTERN = Pattern.compile("^[a-z0-9]+(?:-[a-z0-9]+)*$");
    /**
     * 单次显式注入的技能数量上限。
     */
    private static final int MAX_INJECTION_COUNT = 10;
    /**
     * 资源路径长度上限。
     */
    private static final int MAX_RESOURCE_PATH_LENGTH = 255;

    private final AiSkillMapper skillMapper;
    private final AiSkillFileMapper fileMapper;
    private final ResourceSkillStorage storage;
    private final SkillConverter converter;
    private final SkillContentRenderer renderer;

    private static String normalizeResourcePath(String path) {
        if (path == null || path.isBlank() || path.length() > MAX_RESOURCE_PATH_LENGTH) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, String.valueOf(path));
        }
        String trimmed = path.trim();
        if (trimmed.startsWith("/") || trimmed.indexOf('\\') >= 0) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, trimmed);
        }
        for (String segment : trimmed.split("/", -1)) {
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)) {
                throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, trimmed);
            }
        }
        return trimmed;
    }

    /**
     * 列出已启用且已挂载的技能目录条目。
     *
     * @param mountedNames 当前智能体的挂载技能名集合
     * @return 目录条目，按排序值、名称升序；挂载集合为空返回空列表
     */
    @Override
    @Transactional(readOnly = true)
    public List<SkillCatalogItemVO> listEnabled(Collection<String> mountedNames) {
        if (mountedNames == null || mountedNames.isEmpty()) {
            return List.of();
        }
        return skillMapper.selectEnabledByNames(mountedNames).stream()
                .map(converter::toCatalogItem)
                .toList();
    }

    /**
     * 渲染技能目录。
     *
     * @param mountedNames 当前智能体的挂载技能名集合
     * @return 目录文本；无可用技能返回空串
     */
    @Override
    public String renderCatalog(Collection<String> mountedNames) {
        return renderer.renderCatalog(listEnabled(mountedNames));
    }

    /**
     * 按名称加载已启用技能。
     *
     * @param name         技能名称
     * @param mountedNames 当前智能体的挂载技能名集合
     * @return 技能定义（元数据 + 入口正文 + 资源索引）
     * @throws BusinessException 名称非法、未挂载、不存在、未启用或文件读取失败
     */
    public SkillDefinition loadEnabled(String name, Collection<String> mountedNames) {
        if (name == null || !NAME_PATTERN.matcher(name).matches()) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, name);
        }
        if (mountedNames == null || !mountedNames.contains(name)) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, name);
        }
        AiSkill skill = skillMapper.selectByName(name);
        if (skill == null) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, name);
        }
        if (!skill.isEnabled()) {
            throw new BusinessException(ErrorCode.SKILL_NOT_AVAILABLE);
        }
        return new SkillDefinition(skill, readEntry(skill), fileMapper.selectBySkillId(skill.getId()));
    }

    /**
     * 渲染用户显式点名的技能。
     *
     * @param names        技能名列表（保持顺序，重复只注入一次）
     * @param mountedNames 当前智能体的挂载技能名集合
     * @return 拼接后的指令块；空列表返回空串
     * @throws BusinessException 数量超限或任一技能不可用（不静默跳过）
     */
    @Override
    public String renderForNames(Collection<String> names, Collection<String> mountedNames) {
        if (names == null || names.isEmpty()) {
            return "";
        }
        Set<String> distinct = new LinkedHashSet<>(names);
        if (distinct.size() > MAX_INJECTION_COUNT) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "names");
        }
        List<String> blocks = new ArrayList<>(distinct.size());
        for (String name : distinct) {
            blocks.add(renderer.renderSkillContent(loadEnabled(name, mountedNames)));
        }
        return String.join("\n\n", blocks);
    }

    /**
     * 读取技能资源文本。
     *
     * @param name         技能名称
     * @param path         资源相对路径
     * @param mountedNames 当前智能体的挂载技能名集合
     * @return 资源文本
     * @throws BusinessException 技能不可用、路径非法、资源不存在或文件校验失败
     */
    @Override
    public String readResource(String name, String path, Collection<String> mountedNames) {
        SkillDefinition definition = loadEnabled(name, mountedNames);
        String relativePath = normalizeResourcePath(path);
        AiSkillFile matched = definition.files().stream()
                .filter(file -> relativePath.equals(file.getPath()))
                .findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.SKILL_NOT_FOUND, relativePath));
        byte[] bytes = storage.readVerified(definition.skill().getResourceId(), relativePath,
                matched.getSize(), matched.getSha256());
        return new String(bytes, StandardCharsets.UTF_8);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, SkillAvailability> checkByIds(Collection<Long> skillIds) {
        if (skillIds == null || skillIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, SkillAvailability> result = new HashMap<>();
        for (AiSkill skill : skillMapper.selectAvailabilityByIds(skillIds)) {
            result.put(skill.getId(),
                    new SkillAvailability(skill.getId(), skill.getName(), skill.isEnabled()));
        }
        return result;
    }

    @Override
    public void lockForReference(Collection<Long> skillIds) {
        if (skillIds == null || skillIds.isEmpty()) {
            return;
        }
        skillIds.stream()
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .forEach(skillMapper::lockById);
    }

    /**
     * 读取技能入口正文并校验大小与摘要。
     *
     * @param skill 技能元数据
     * @return 正文文本
     */
    private String readEntry(AiSkill skill) {
        byte[] bytes = storage.readVerified(skill.getResourceId(), SkillPackageReader.ENTRY_FILE,
                skill.getEntrySize(), skill.getEntrySha256());
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
