package com.dayixia.ai.workspace.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 用户工作区实体（ai_workspace）。
 */
@Getter
@Setter
@TableName("ai_workspace")
public class AiWorkspace {

    /**
     * 主键 ID。
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 属主用户 ID；每用户至多一个未删除工作区。
     */
    private Long ownerUserId;

    /**
     * 工作区名称。
     */
    private String name;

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
