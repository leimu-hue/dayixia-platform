package com.dayixia.ai.skill.domain;

import com.dayixia.ai.skill.api.enums.SkillBatchItemStatus;
import com.dayixia.ai.skill.api.model.SkillImportWarningVO;
import com.dayixia.ai.skill.api.model.SkillVO;

import java.util.List;

/**
 * 单项写入结果：批量提交与重新同步共用。
 *
 * @param skill    写入后的技能摘要
 * @param created  是否新建
 * @param changed  内容是否发生变化；摘要相同且覆盖时为 false
 * @param warnings 解析警告
 */
public record SkillWriteResult(SkillVO skill, boolean created, boolean changed, List<SkillImportWarningVO> warnings) {

    /**
     * 映射为逐项结果状态：新建 → {@code CREATED}，覆盖且内容变化 → {@code UPDATED}，否则无变化。
     *
     * @return 逐项结果状态
     */
    public SkillBatchItemStatus itemStatus() {
        if (created) {
            return SkillBatchItemStatus.CREATED;
        }
        return changed ? SkillBatchItemStatus.UPDATED : SkillBatchItemStatus.UNCHANGED;
    }
}
