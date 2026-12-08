package com.dayixia.ai.skill.importer.exception;

import com.dayixia.ai.skill.api.model.SkillImportCandidateVO;
import com.dayixia.ai.skill.api.model.SkillImportWarningVO;

import java.util.List;

/**
 * 包内存在多个技能且未指定 path 的内部信号。
 *
 * <p>不是业务错误：由导入服务捕获后返回 {@code needPath = true} 的成功响应，
 * 让管理员按候选路径重新提交，此时不写入任何数据。
 */
public class SkillPathRequiredException extends RuntimeException {

    private final transient List<SkillImportCandidateVO> candidates;
    private final transient List<SkillImportWarningVO> warnings;

    public SkillPathRequiredException(List<SkillImportCandidateVO> candidates, List<SkillImportWarningVO> warnings) {
        super("skill path required");
        this.candidates = List.copyOf(candidates);
        this.warnings = List.copyOf(warnings);
    }

    public List<SkillImportCandidateVO> candidates() {
        return candidates;
    }

    public List<SkillImportWarningVO> warnings() {
        return warnings;
    }
}
