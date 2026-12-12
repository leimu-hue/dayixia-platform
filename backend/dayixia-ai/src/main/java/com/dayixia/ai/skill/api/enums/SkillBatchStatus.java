package com.dayixia.ai.skill.api.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import lombok.Getter;

import java.util.Set;

/**
 * 暂存批次状态（7 态，唯一状态机）。
 *
 * <p>准备、查询、放弃、提交共用本枚举；候选项状态与逐项结果状态是独立枚举。
 * 提交只允许 {@code SELECTABLE} 与 {@code PARTIAL}，放弃允许 {@code PREPARING} / {@code SELECTABLE} /
 * {@code PARTIAL} / {@code FAILED}——{@code PREPARING} 必须可放弃，否则它占着活跃槽位却既不能继续
 * （候选还没生成）也不能放弃，用户只能干等超时回收；清理成功后物理删除索引行，不引入「已清理」第八态。
 */
@Getter
public enum SkillBatchStatus {

    /**
     * 取源与解包中。
     */
    PREPARING("PREPARING"),
    /**
     * 候选已生成，等待勾选；无锚点时候选为空、warnings 说明原因。
     */
    SELECTABLE("SELECTABLE"),
    /**
     * 存在失败项，可对失败项重试。
     */
    PARTIAL("PARTIAL"),
    /**
     * 全部成功。
     */
    COMMITTED("COMMITTED"),
    /**
     * 超过有效期。
     */
    EXPIRED("EXPIRED"),
    /**
     * 已放弃。
     */
    ABANDONED("ABANDONED"),
    /**
     * 取源或扫描失败。
     */
    FAILED("FAILED");

    /**
     * 可提交状态。
     */
    private static final Set<SkillBatchStatus> COMMITTABLE = Set.of(SELECTABLE, PARTIAL);
    /**
     * 可放弃状态。
     */
    private static final Set<SkillBatchStatus> ABANDONABLE = Set.of(PREPARING, SELECTABLE, PARTIAL, FAILED);
    /**
     * 占用活跃槽位的状态：PARTIAL 仍需重试，不释放。
     */
    private static final Set<SkillBatchStatus> ACTIVE = Set.of(PREPARING, SELECTABLE, PARTIAL);

    @EnumValue
    private final String code;

    SkillBatchStatus(String code) {
        this.code = code;
    }

    /**
     * 按库值解析状态。
     *
     * @param code 库值，可为 null
     * @return 对应状态；null 或未知取值返回 null，由调用方按数据异常处理
     */
    public static SkillBatchStatus ofCode(String code) {
        if (code == null) {
            return null;
        }
        for (SkillBatchStatus status : values()) {
            if (status.code.equals(code)) {
                return status;
            }
        }
        return null;
    }

    public String code() {
        return code;
    }

    /**
     * 是否可提交。
     *
     * @return 可提交时为 true
     */
    public boolean isCommittable() {
        return COMMITTABLE.contains(this);
    }

    /**
     * 是否可放弃。
     *
     * @return 可放弃时为 true
     */
    public boolean isAbandonable() {
        return ABANDONABLE.contains(this);
    }

    /**
     * 是否仍占用活跃槽位。
     *
     * @return {@code PREPARING} / {@code SELECTABLE} / {@code PARTIAL} 为 true
     */
    public boolean isActive() {
        return ACTIVE.contains(this);
    }
}
