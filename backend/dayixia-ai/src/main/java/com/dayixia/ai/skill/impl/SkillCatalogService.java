package com.dayixia.ai.skill.impl;

import com.dayixia.ai.skill.api.SkillAvailabilityChecker;
import com.dayixia.ai.skill.api.SkillCatalog;
import com.dayixia.ai.skill.api.SkillVersionQuery;
import com.dayixia.ai.skill.api.model.SkillAvailability;
import com.dayixia.ai.skill.api.model.SkillCatalogItemVO;
import com.dayixia.ai.skill.converter.SkillVersionConverter;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.ai.skill.mapper.AiSkillMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 提供运行时技能目录与可用性检查能力。
 */
@Service
@RequiredArgsConstructor
public class SkillCatalogService implements SkillCatalog, SkillAvailabilityChecker {

    private final AiSkillMapper skillMapper;
    private final SkillVersionQuery versionQuery;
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
}
