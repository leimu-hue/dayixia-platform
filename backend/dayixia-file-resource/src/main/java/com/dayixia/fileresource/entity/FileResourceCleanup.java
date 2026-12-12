package com.dayixia.fileresource.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.dayixia.fileresource.api.enums.CleanupStatus;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("file_resource_cleanup")
public class FileResourceCleanup {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String resourceRef;
    private String storeType;
    private String reason;
    private CleanupStatus status;
    private Integer attempts;
    private LocalDateTime nextAttemptAt;
    private String lastError;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
    @TableField(fill = FieldFill.INSERT)
    private Long createUserId;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updateUserId;
    @TableField("is_deleted")
    private Integer deleted;
}
