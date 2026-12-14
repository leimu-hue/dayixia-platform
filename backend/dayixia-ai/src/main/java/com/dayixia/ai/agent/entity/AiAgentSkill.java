package com.dayixia.ai.agent.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 智能体技能关系表实体（ai_agent_skill）。
 *
 * <p>{@code skillName} 是挂载时的名称快照，展示与运行时读取不依赖跨领域 join；
 * 生成列 {@code active_skill_id} 只用于条件唯一，不映射、不读写。
 */
@Getter
@Setter
@TableName("ai_agent_skill")
public class AiAgentSkill {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 智能体 ID。
     */
    private Long agentId;

    /**
     * 技能 ID。
     */
    private Long skillId;

    /**
     * 挂载时的技能名称快照。
     */
    private String skillName;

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
