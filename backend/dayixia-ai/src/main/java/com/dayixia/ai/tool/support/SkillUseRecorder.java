package com.dayixia.ai.tool.support;

import com.dayixia.ai.skill.api.model.SkillUseMeta;

/**
 * 单次工具调用的技能版本使用元信息收集器。
 *
 * <p>由工具执行器每次调用新建并注入 {@code ToolContext}，技能工具成功执行时写入，
 * 工具执行结束后由执行器 {@link #drain()} 取走并清空，避免跨调用串联。
 */
public final class SkillUseRecorder {

    private SkillUseMeta meta;

    /**
     * 记录技能使用元信息。
     *
     * @param meta 技能使用元信息
     */
    public synchronized void record(SkillUseMeta meta) {
        if (meta != null) {
            this.meta = meta;
        }
    }

    /**
     * 取走并清空当前记录。
     *
     * @return 已记录的元信息；未记录返回 null
     */
    public synchronized SkillUseMeta drain() {
        SkillUseMeta current = this.meta;
        this.meta = null;
        return current;
    }
}
