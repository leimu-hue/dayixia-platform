package com.dayixia.ai.skill.importer.model;

import com.dayixia.ai.skill.api.enums.SkillCandidateStatus;
import com.dayixia.ai.skill.api.model.SkillImportWarningVO;

import java.util.List;

/**
 * 锚点扫描出的候选技能。
 *
 * @param rootPath   裁剪后的技能根相对路径，直接作为候选路径与提交项；根级技能为空串
 * @param sourcePath 来源内完整技能目录：剥掉包装目录后、未裁剪扫描根；根级技能为空串
 * @param name       说明文件声明的技能名称；解析失败为空串
 * @param fileCount  该技能目录内允许导入的非锚点文件数
 * @param status     {@code READY} / {@code INVALID}
 * @param message    解析失败的技术说明，不承载国际化文案
 * @param warnings   该候选自身的解析提示（目录名与名称不一致、存在被收敛的嵌套技能等）
 */
public record SkillAnchor(String rootPath, String sourcePath, String name, int fileCount,
                          SkillCandidateStatus status, String message, List<SkillImportWarningVO> warnings) {

    /**
     * 是否可提交。
     *
     * @return 说明文件可解析时为 true
     */
    public boolean isReady() {
        return status == SkillCandidateStatus.READY;
    }
}
