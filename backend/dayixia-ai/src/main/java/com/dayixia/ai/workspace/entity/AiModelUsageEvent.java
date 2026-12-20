package com.dayixia.ai.workspace.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.dayixia.ai.workspace.api.enums.ModelUsageType;
import com.dayixia.ai.workspace.api.enums.TokenUsageSource;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 模型调用用量明细实体（ai_model_usage_event）。
 */
@Getter
@Setter
@TableName("ai_model_usage_event")
public class AiModelUsageEvent {

    /**
     * 主键 ID。
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 所属会话 ID。
     */
    private Long sessionId;

    /**
     * 触发本轮调用的用户输入消息 ID。
     */
    private Long userMessageId;

    /**
     * 本轮内模型调用序号，从 1 开始。
     */
    private Integer callNo;

    /**
     * 调用用途：CHAT / CONTEXT_COMPACTION。
     */
    private ModelUsageType usageType;

    /**
     * 模型 ID 快照；未知为 0。
     */
    private Long modelId;

    /**
     * 模型名称快照；未知为空串。
     */
    private String modelName;

    /**
     * prompt token 数。
     */
    private Long promptTokenCount;

    /**
     * completion token 数。
     */
    private Long completionTokenCount;

    /**
     * 用量来源：REPORTED / ESTIMATED / UNAVAILABLE。
     */
    private TokenUsageSource usageSource;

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
