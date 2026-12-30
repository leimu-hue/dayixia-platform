package com.dayixia.ai.agent.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.dayixia.common.enums.EnabledStatus;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 智能体主表实体（ai_agent）。
 *
 * <p>只保存元数据：模型、技能、工具与渠道绑定关系分别落在关系表；
 * 生成列 {@code active_name} 只用于「未删除记录名称唯一」，不映射、不读写。
 */
@Getter
@Setter
@TableName("ai_agent")
public class AiAgent {

    /**
     * 主键 ID。
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 智能体名称，未删除记录内唯一。
     */
    private String name;

    /**
     * 简介。
     */
    private String description;

    /**
     * 图标 key 或 emoji，不存上传文件。
     */
    private String icon;

    /**
     * 系统提示词，UTF-8 不超过 16 KB。
     */
    private String systemPrompt;

    /**
     * 欢迎语。
     */
    private String welcomeMessage;

    /**
     * 推荐问题 JSON 数组文本，最多 6 条。
     */
    private String suggestedQuestions;

    /**
     * 上下文压缩配置 JSON，空对象表示默认配置。
     */
    private String compactionConfig;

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
