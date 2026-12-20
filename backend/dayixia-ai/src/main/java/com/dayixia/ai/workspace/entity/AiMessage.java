package com.dayixia.ai.workspace.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.dayixia.ai.workspace.api.enums.MessageStatus;
import com.dayixia.ai.workspace.api.enums.MessageType;
import com.dayixia.ai.workspace.api.enums.PlatformNoticeType;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 消息实体（ai_message），不映射生成列 active_client_message_id。
 */
@Getter
@Setter
@TableName("ai_message")
public class AiMessage {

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
     * 消息大类：USER_INPUT / MODEL_OUTPUT / TOOL_RESULT / PLATFORM_NOTICE。
     */
    private MessageType messageType;

    /**
     * 平台通知子类型；非平台通知为 NONE。
     */
    private PlatformNoticeType noticeType;

    /**
     * 平台通知结构化 JSON 文本；默认 {}。
     */
    private String noticeData;

    /**
     * 消息正文。
     */
    private String content;

    /**
     * 消息状态：STREAMING / SUCCESS / FAILED。
     */
    private MessageStatus status;

    /**
     * 流式内容版本号，每次内容更新递增。
     */
    private Integer contentVersion;

    /**
     * 模型输出中的工具调用 JSON 数组文本；默认 []。
     */
    private String toolCalls;

    /**
     * 工具结果对应的调用 ID。
     */
    private String toolCallId;

    /**
     * 工具结果对应的工具名。
     */
    private String toolName;

    /**
     * 技能 ID；非技能工具结果为 0。
     */
    private Long skillId;

    /**
     * 技能版本 ID；非技能工具结果为 0。
     */
    private Long skillVersionId;

    /**
     * 技能名称；非技能工具结果为空串。
     */
    private String skillName;

    /**
     * 技能版本修订号；非技能工具结果为 0。
     */
    private Integer skillRevision;

    /**
     * 技能版本包摘要；非技能工具结果为空串。
     */
    private String skillDigest;

    /**
     * 技能资源相对路径；加载技能正文为空串。
     */
    private String skillPath;

    /**
     * 智能体 ID 快照；无则为 0。
     */
    private Long agentId;

    /**
     * 智能体名称快照；无则为空串。
     */
    private String agentName;

    /**
     * 模型 ID 快照；无则为 0。
     */
    private Long modelId;

    /**
     * 模型名称快照；无则为空串。
     */
    private String modelName;

    /**
     * completion token 数；未知为 0。
     */
    private Integer tokenCount;

    /**
     * 用户输入幂等键；同会话内有效。
     */
    private String clientMessageId;

    /**
     * 错误码；无错误为 0。
     */
    private Integer errorCode;

    /**
     * 错误信息；无错误为空串。
     */
    private String errorMessage;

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
