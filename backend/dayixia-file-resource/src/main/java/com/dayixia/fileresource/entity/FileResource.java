package com.dayixia.fileresource.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.dayixia.fileresource.api.enums.CleanupReason;
import com.dayixia.fileresource.api.enums.ResourceStatus;
import com.dayixia.fileresource.api.enums.StoreType;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 文件资源登记行，承载元数据与回收状态。
 */
@Getter
@Setter
@TableName("file_resource")
public class FileResource {

    /**
     * 主键；资源提交后即对外暴露的资源 id。
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 调用方声明的业务相对位置，用于归属校验与容量统计，不含物理路径。
     */
    private String relativePath;

    /**
     * 物理存储类型，决定由哪个存储后端读写该资源。
     */
    private StoreType storeType;

    /**
     * 存储层生成的物理位置或对象键，不对外暴露，也不允许调用方指定。
     */
    private String storageKey;

    /**
     * 内容类型；登记时为空则补默认类型。
     */
    private String contentType;

    /**
     * 内容字节数；写入中为 0，提交时按实际写入长度回填。
     */
    private Long sizeBytes;

    /**
     * 生命周期状态：写入中 → 可读 → 待删除 → 已回收。
     */
    private ResourceStatus status;

    /**
     * 申请删除时登记的原因，供清理任务和排查使用。
     */
    private CleanupReason reason;

    /**
     * 清理失败累计次数，用于计算退避间隔。
     */
    private Integer attempts;

    /**
     * 待删除资源的下次清理时间，失败后按退避向后推。
     */
    private LocalDateTime nextAttemptAt;

    /**
     * 最近一次清理失败的异常类型，清理成功后清空。
     */
    private String lastError;

    /**
     * 清理任务当前领取凭证；空串表示未领取。
     */
    private String cleanupClaimToken;

    /**
     * 清理任务领取租约到期时间。
     */
    private LocalDateTime cleanupClaimExpiresAt;

    /**
     * 创建时间，由持久层填充。
     */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /**
     * 更新时间，由持久层填充。
     */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    /**
     * 创建人 id，由持久层填充；无操作人时为 0。
     */
    @TableField(fill = FieldFill.INSERT)
    private Long createUserId;

    /**
     * 更新人 id，由持久层填充；无操作人时为 0。
     */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updateUserId;

    /**
     * 通用审计用逻辑删除标记，恒为 0；资源回收由 {@link #status} 承载，不走此列。
     */
    @TableField("is_deleted")
    private Integer deleted;
}
