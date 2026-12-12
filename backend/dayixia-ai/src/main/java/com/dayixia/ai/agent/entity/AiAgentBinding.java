package com.dayixia.ai.agent.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 智能体渠道绑定表实体（ai_agent_binding）。
 *
 * <p>一个渠道账号当前只有一行有效绑定；切换时旧行逻辑删除，再插入新行。
 * 不冗余渠道字段，渠道展示信息由渠道模块提供。
 */
@Getter
@Setter
@TableName("ai_agent_binding")
public class AiAgentBinding {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 智能体 ID。
     */
    private Long agentId;

    /**
     * 渠道账号 ID。
     */
    private Long channelAccountId;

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
