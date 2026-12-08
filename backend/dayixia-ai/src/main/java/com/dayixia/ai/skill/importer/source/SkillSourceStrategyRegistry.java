package com.dayixia.ai.skill.importer.source;

import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 来源策略注册表：按来源类型选择策略。
 *
 * <p>启动期校验「同一类型不被两个策略声明」与「每个类型都有策略」，缺失即启动失败，
 * 避免运行期才暴露配置漏项。
 */
@Component
public class SkillSourceStrategyRegistry {

    private final Map<SkillSourceType, SkillSourceStrategy> strategies;

    public SkillSourceStrategyRegistry(List<SkillSourceStrategy> strategyList) {
        Map<SkillSourceType, SkillSourceStrategy> mapping = new EnumMap<>(SkillSourceType.class);
        for (SkillSourceStrategy strategy : strategyList) {
            for (SkillSourceType type : strategy.types()) {
                if (mapping.putIfAbsent(type, strategy) != null) {
                    throw new IllegalStateException("Duplicate skill source strategy for " + type);
                }
            }
        }
        for (SkillSourceType type : SkillSourceType.values()) {
            if (!mapping.containsKey(type)) {
                throw new IllegalStateException("Missing skill source strategy for " + type);
            }
        }
        this.strategies = Map.copyOf(mapping);
    }

    /**
     * 按来源类型取策略。
     *
     * @param type 来源类型
     * @return 对应策略
     * @throws BusinessException 类型不受支持
     */
    public SkillSourceStrategy get(SkillSourceType type) {
        SkillSourceStrategy strategy = strategies.get(type);
        if (strategy == null) {
            throw new BusinessException(ErrorCode.SKILL_SOURCE_UNSUPPORTED);
        }
        return strategy;
    }
}
