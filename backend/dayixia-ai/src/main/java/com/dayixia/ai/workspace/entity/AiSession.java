package com.dayixia.ai.workspace.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.dayixia.ai.workspace.api.enums.SessionStatus;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 会话实体（ai_session），不映射生成列 active_project_id。
 */
@Getter
@Setter
@TableName("ai_session")
public class AiSession {

    /**
     * 主键 ID。
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 所属项目 ID。
     */
    private Long projectId;

    /**
     * 会话标题；默认「新会话」，首条用户消息自动生成。
     */
    private String title;

    /**
     * 会话状态：ACTIVE / HISTORY。
     */
    private SessionStatus status;

    /**
     * 绑定渠道账号 ID；对话按该账号解析智能体。
     */
    private Long channelAccountId;

    /**
     * 是否正在生成回复。
     */
    private Boolean generating;

    /**
     * 本轮生成标志抢占时间，仅用于超时回收判断。
     */
    private LocalDateTime generatingSince;

    /**
     * 当前生成持有者请求凭证；空串表示未持有。
     */
    private String generatingToken;

    /**
     * 当前生效上下文快照 ID；无快照为 0。
     */
    private Long activeContextSnapshotId;

    /**
     * 会话事件版本，用于事件追加与压缩 CAS。
     */
    private Long eventVersion;

    /**
     * 最近消息时间。
     */
    private LocalDateTime lastMessageAt;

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
