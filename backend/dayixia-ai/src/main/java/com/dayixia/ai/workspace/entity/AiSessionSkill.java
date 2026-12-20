package com.dayixia.ai.workspace.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.dayixia.ai.workspace.api.enums.SessionSkillInvalidReason;
import com.dayixia.ai.workspace.api.enums.SessionSkillStatus;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 会话技能冻结实体（ai_session_skill）。
 */
@Getter
@Setter
@TableName("ai_session_skill")
public class AiSessionSkill {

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
     * 技能 ID；同一会话内一个技能仅一条冻结记录。
     */
    private Long skillId;

    /**
     * 冻结版本 ID。
     */
    private Long versionId;

    /**
     * 冻结状态：ACTIVE / INVALIDATED。
     */
    private SessionSkillStatus status;

    /**
     * 失效原因；有效时为 NONE。
     */
    private SessionSkillInvalidReason invalidReason;

    /**
     * 冻结时技能描述快照，目录渲染优先使用。
     */
    private String descriptionSnapshot;

    /**
     * 失效时间；有效时记录最近刷新时间。
     */
    private LocalDateTime invalidatedTime;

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
