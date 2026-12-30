package com.dayixia.ai.workspace.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.dayixia.ai.agent.api.enums.CompactionMode;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 会话上下文快照实体（ai_context_snapshot）。
 */
@Getter
@Setter
@TableName("ai_context_snapshot")
public class AiContextSnapshot {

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
     * 快照版本号，同一会话内递增。
     */
    private Integer versionNo;

    /**
     * 摘要覆盖到的最后一条消息 ID。
     */
    private Long coveredThroughMessageId;

    /**
     * 摘要正文。
     */
    private String summaryContent;

    /**
     * 生成摘要的模型 ID；未知为 0。
     */
    private Long modelId;

    /**
     * 生成摘要的模型名称；未知为空串。
     */
    private String modelName;

    /**
     * 压缩方式：WINDOW / MODEL_SUMMARY。
     */
    private CompactionMode compactionMode;

    /**
     * 压缩触发方式快照：CONTEXT_PERCENT / TOKEN_COUNT / 空串。
     */
    private String triggerType;

    /**
     * 压缩触发阈值快照。
     */
    private Integer triggerValue;

    /**
     * 压缩保留窗口条数快照。
     */
    private Integer windowSize;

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
