package com.dayixia.ai.agent.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 智能体工具关系表实体（ai_agent_tool）。
 *
 * <p>{@code toolKey} 存工具名（{@code @Tool#name}），人工改库出现未知名称时仍能读出并过滤；
 * 生成列 {@code active_tool_key} 只用于条件唯一，不映射、不读写。
 */
@Getter
@Setter
@TableName("ai_agent_tool")
public class AiAgentTool {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 智能体 ID。
     */
    private Long agentId;

    /**
     * 工具名，如 {@code read_file}。
     */
    private String toolKey;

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
