package com.dayixia.ai.skill.api.model;

import java.util.List;

/**
 * 导入 / 重新同步结果。
 *
 * @param skill      导入后的技能摘要；需要指定 path 时为 null
 * @param created    是否新建
 * @param changed    内容是否发生变化；摘要相同且覆盖时为 false
 * @param needPath   包内存在多个技能且未指定 path 时为 true，此时不写入任何数据
 * @param candidates 候选技能清单，无候选时为空列表
 * @param warnings   导入警告
 */
public record SkillImportResultVO(
        SkillVO skill,
        boolean created,
        boolean changed,
        boolean needPath,
        List<SkillImportCandidateVO> candidates,
        List<SkillImportWarningVO> warnings) {

    /**
     * 多技能包待指定路径的结果：不写库、不写文件。
     *
     * @param candidates 候选清单
     * @param warnings   解析警告
     * @return 成功响应体
     */
    public static SkillImportResultVO pathRequired(List<SkillImportCandidateVO> candidates,
                                                   List<SkillImportWarningVO> warnings) {
        return new SkillImportResultVO(null, false, false, true, candidates, warnings);
    }
}
