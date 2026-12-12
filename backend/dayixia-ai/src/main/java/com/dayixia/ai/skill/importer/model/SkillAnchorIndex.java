package com.dayixia.ai.skill.importer.model;

import com.dayixia.ai.skill.api.model.SkillImportWarningVO;

import java.util.List;

/**
 * 锚点扫描结果。
 *
 * @param rootAnchor    是否包根即技能根（根级存在说明文件，整包按单技能处理）
 * @param wrapperPrefix 被剥掉的单层包装目录前缀（含结尾 {@code /}），未剥时为空串
 * @param anchors       收敛嵌套后的候选技能，按路径字典序
 * @param warnings      扫描级提示：无锚点目录、跳过文件计数等
 */
public record SkillAnchorIndex(boolean rootAnchor, String wrapperPrefix, List<SkillAnchor> anchors,
                               List<SkillImportWarningVO> warnings) {
}
