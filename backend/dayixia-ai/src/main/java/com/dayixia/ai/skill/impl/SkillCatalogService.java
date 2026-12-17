package com.dayixia.ai.skill.impl;

import com.dayixia.ai.skill.api.SkillAvailabilityChecker;
import com.dayixia.ai.skill.api.SkillCatalog;
import com.dayixia.ai.skill.api.SkillVersionQuery;
import com.dayixia.ai.skill.api.model.SkillAvailability;
import com.dayixia.ai.skill.api.model.SkillCatalogItemVO;
import com.dayixia.ai.skill.api.model.SkillVersionDefinition;
import com.dayixia.ai.skill.api.model.SkillVersionFileVO;
import com.dayixia.ai.skill.converter.SkillVersionConverter;
import com.dayixia.ai.skill.domain.SkillDefinition;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.ai.skill.entity.AiSkillFile;
import com.dayixia.ai.skill.mapper.AiSkillMapper;
import com.dayixia.ai.skill.service.SkillContentRenderer;
import com.dayixia.ai.support.archive.exception.ArchiveException;
import com.dayixia.ai.support.archive.util.ArchivePaths;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.regex.Pattern;

/**
 * 提供运行时技能目录、正文与资源读取能力。
 */
@Service
@RequiredArgsConstructor
public class SkillCatalogService implements SkillCatalog, SkillAvailabilityChecker {

    private static final Pattern NAME_PATTERN = Pattern.compile("^[a-z0-9]+(?:-[a-z0-9]+)*$");
    private static final int MAX_INJECTION_COUNT = 10;
    private static final int MAX_RESOURCE_PATH_LENGTH = 255;

    private final AiSkillMapper skillMapper;
    private final SkillVersionQuery versionQuery;
    private final SkillContentRenderer renderer;
    private final SkillVersionConverter converter;

    @Override
    @Transactional(readOnly = true)
    public List<SkillCatalogItemVO> listEnabled(Collection<String> mountedNames) {
        if (mountedNames == null || mountedNames.isEmpty()) {
            return List.of();
        }
        return versionQuery.listEnabledPublishedByNames(mountedNames).stream()
                .map(converter::toCatalogItem)
                .toList();
    }

    @Override
    public String renderCatalog(Collection<String> mountedNames) {
        return renderer.renderCatalog(listEnabled(mountedNames));
    }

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
        if (!skill.isEnabled() || skill.getCurrentVersionId() == null || skill.getCurrentVersionId() == 0) {
            throw new BusinessException(ErrorCode.SKILL_NOT_AVAILABLE);
        }
        SkillVersionDefinition definition = versionQuery.loadVersionDefinition(skill.getCurrentVersionId());
        return new SkillDefinition(skill, definition.entryContent(), files(skill.getId(), definition.files()),
                definition.versionId());
    }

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

    @Override
    public String readResource(String name, String path, Collection<String> mountedNames) {
        String relativePath = normalizeResourcePath(path);
        SkillDefinition definition = loadEnabled(name, mountedNames);
        if (definition.files().stream().noneMatch(file -> relativePath.equals(file.getPath()))) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, relativePath);
        }
        return versionQuery.readVersionResource(definition.versionId(), relativePath);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, SkillAvailability> checkByIds(Collection<Long> skillIds) {
        if (skillIds == null || skillIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, SkillAvailability> result = new HashMap<>();
        for (AiSkill skill : skillMapper.selectAvailabilityByIds(skillIds)) {
            boolean available = skill.isEnabled() && skill.getCurrentVersionId() != null
                    && skill.getCurrentVersionId() > 0;
            result.put(skill.getId(), new SkillAvailability(skill.getId(), skill.getName(), available));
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

    private List<AiSkillFile> files(Long skillId, List<SkillVersionFileVO> source) {
        return source.stream().map(file -> converter.toSkillFile(skillId, file)).toList();
    }

    private static String normalizeResourcePath(String path) {
        try {
            return ArchivePaths.requireSafeEntryPath(path, MAX_RESOURCE_PATH_LENGTH);
        } catch (ArchiveException e) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, e, path == null ? "" : path);
        }
    }
}
