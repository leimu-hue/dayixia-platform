package com.dayixia.ai.agent.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.dayixia.common.enums.YesNo;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 智能体模型关系表实体（ai_agent_model）。
 *
 * <p>属于智能体领域：渠道绑定关系本身只存 agentId / channelAccountId，不存模型。
 * 当前最小实现只映射绑定前置校验所需的默认模型查询，完整能力挂载由智能体专题补齐。
 */
@Getter
@Setter
@TableName("ai_agent_model")
public class AiAgentModel {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 智能体 ID。
     */
    private Long agentId;

    /**
     * 模型 ID。
     */
    private Long modelId;

    /**
     * 默认模型标记。
     */
    @TableField("is_default")
    private YesNo isDefault;

    /**
     * 展示顺序，升序。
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
}
