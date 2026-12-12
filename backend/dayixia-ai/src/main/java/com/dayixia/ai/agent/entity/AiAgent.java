package com.dayixia.ai.agent.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.dayixia.common.enums.EnabledStatus;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 智能体主表实体（ai_agent）。
 *
 * <p>当前仅承载渠道绑定需要的标识与状态字段；完整智能体配置由智能体专题补齐。
 */
@Getter
@Setter
@TableName("ai_agent")
public class AiAgent {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 智能体名称。
     */
    private String name;

    /**
     * 状态：ENABLED-启用，DISABLED-停用。
     */
    private EnabledStatus status;

    /**
     * 排序值，升序。
     */
    private Integer sort;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableField(fill = FieldFill.INSERT)
    private Long createUserId;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updateUserId;

    @TableField("is_deleted")
    @TableLogic
    private Integer deleted;

    /**
     * 是否处于启用状态。
     *
     * @return 状态为启用时为 true
     */
    public boolean isEnabled() {
        return status != null && status.isEnabled();
    }
}
