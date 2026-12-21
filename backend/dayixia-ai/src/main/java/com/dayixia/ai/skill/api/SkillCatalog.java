package com.dayixia.ai.skill.api;

import com.dayixia.ai.skill.api.model.SkillCatalogItemVO;

import java.util.Collection;
import java.util.List;

/**
 * 技能运行契约：只暴露工具与对话层需要的方法。
 *
 * <p>挂载集合由调用方传入，实现只做「已挂载 + 已启用 + 未删除」校验。
 */
public interface SkillCatalog {

    /**
     * 列出已启用且已挂载的技能目录条目。
     *
     * @param mountedNames 当前智能体的挂载技能名集合
     * @return 目录条目，按排序值、名称升序；挂载集合为空返回空列表
     */
    List<SkillCatalogItemVO> listEnabled(Collection<String> mountedNames);
}
