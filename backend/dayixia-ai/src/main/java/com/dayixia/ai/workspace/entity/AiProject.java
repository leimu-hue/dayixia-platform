package com.dayixia.ai.workspace.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.dayixia.ai.workspace.api.enums.DataPurgeStatus;
import com.dayixia.ai.workspace.api.enums.ProjectInitSource;
import com.dayixia.ai.workspace.api.enums.ProjectInitStatus;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 项目实体（ai_project），不映射生成列 active_name。
 */
@Getter
@Setter
@TableName("ai_project")
public class AiProject {

    /**
     * 主键 ID。
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 所属工作区 ID。
     */
    private Long workspaceId;

    /**
     * 入口渠道账号 ID，创建时确定后不可修改。
     */
    private Long channelAccountId;

    /**
     * 项目名称；同一工作区未删除项目内唯一。
     */
    private String name;

    /**
     * 项目描述。
     */
    private String description;

    /**
     * 初始内容来源：BLANK / ZIP / GITHUB。
     */
    private ProjectInitSource initSource;

    /**
     * 初始内容状态：IMPORTING / READY / FAILED。
     */
    private ProjectInitStatus initStatus;

    /**
     * 归一化后的初始内容来源地址；空白项目为空串。
     */
    private String initSourceUrl;

    /**
     * 最近一次导入失败错误码；成功或无失败为 0。
     */
    private Integer initErrorCode;

    /**
     * 最近一次导入失败摘要；无失败为空串。
     */
    private String initErrorDetail;

    /**
     * 累计导入尝试次数。
     */
    private Integer initAttempts;

    /**
     * 导入任务当前领取凭证；空串表示未领取。
     */
    private String initClaimToken;

    /**
     * 导入任务领取租约到期时间。
     */
    private LocalDateTime initClaimExpiresAt;

    /**
     * 项目目录清理状态。
     */
    private DataPurgeStatus dataPurgeStatus;

    /**
     * 累计清理尝试次数。
     */
    private Integer dataPurgeAttempts;

    /**
     * 下次清理时间。
     */
    private LocalDateTime dataPurgeNextAt;

    /**
     * 最近一次清理失败摘要；无失败为空串。
     */
    private String dataPurgeError;

    /**
     * 项目目录清理当前领取凭证；空串表示未领取。
     */
    private String dataPurgeClaimToken;

    /**
     * 项目目录清理领取租约到期时间。
     */
    private LocalDateTime dataPurgeClaimExpiresAt;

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
