package com.dayixia.ai.workspace.entity;

import com.baomidou.mybatisplus.annotation.*;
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
