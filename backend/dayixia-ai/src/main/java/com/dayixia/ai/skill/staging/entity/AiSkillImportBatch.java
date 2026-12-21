package com.dayixia.ai.skill.staging.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.dayixia.ai.skill.api.enums.SkillBatchPurpose;
import com.dayixia.ai.skill.api.enums.SkillBatchStatus;
import com.dayixia.ai.skill.api.enums.SkillSourceType;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 技能导入暂存批次实体（ai_skill_import_batch）。
 *
 * <p>暂存索引与正式技能索引分离：批次有生命周期且可被放弃，混入 {@code ai_skill} 会污染列表、
 * 目录与摘要判定。清理成功即物理删除本行，因此不使用 {@code @TableLogic}，{@code is_deleted} 固定为 0。
 * 活跃槽位 {@code active_slot} 由唯一约束原子保证单创建者最多一个活跃导入批次。
 */
@Getter
@Setter
@TableName("ai_skill_import_batch")
public class AiSkillImportBatch {

    /**
     * 批次标识，32 位小写十六进制 UUID，服务端生成。
     */
    @TableId(type = IdType.INPUT)
    private String batchId;

    /**
     * 用途：IMPORT-管理员导入，RESYNC-重新同步一次性批次。
     */
    private SkillBatchPurpose purpose;

    /**
     * 批次状态，取值见 {@link SkillBatchStatus}。
     */
    private SkillBatchStatus status;

    /**
     * 来源类型：UPLOAD / GITHUB / URL。
     */
    private SkillSourceType sourceType;

    /**
     * 归一化来源地址（不含查询串）；上传为空串。
     */
    private String sourceUrl;

    /**
     * 实际分支 / 标签 / 提交；上传与直链为空串。
     */
    private String sourceRef;

    /**
     * 批次级扫描根：GITHUB 为仓库内子目录，URL 直链为包内子目录；空串表示来源根。
     */
    private String scanRoot;

    /**
     * 上传来源原始文件名（basename 清洗后）；远程来源为空串。
     */
    private String sourceFileName;

    /**
     * 原始包资源 ID；0 表示尚未落盘。
     */
    private Long packageResourceId;

    /**
     * 活跃槽位：{@code owner:<用户ID>} 占用，{@code released:<批次ID>} / {@code resync:<批次ID>} 不占槽。
     */
    private String activeSlot;

    /**
     * 来源包落盘字节数。
     */
    private Long archiveBytes;

    /**
     * 候选技能总数（全量，不受单页上限影响）。
     */
    private Integer candidateTotal;

    /**
     * 扫描级警告清单（JSON 数组文本）。
     */
    private String warnings;

    /**
     * 有效期截止时间，创建时按 ttl 计算写入。
     */
    private LocalDateTime expiresAt;

    /**
     * 准备阶段到期时间，创建时按准备超时阈值计算写入。
     */
    private LocalDateTime prepareExpiresAt;

    /**
     * 终态批次清理当前领取凭证；空串表示未领取。
     */
    private String cleanupClaimToken;

    /**
     * 终态批次清理领取租约到期时间。
     */
    private LocalDateTime cleanupClaimExpiresAt;

    /**
     * 创建时间（持久层填充）。
     */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /**
     * 更新时间（持久层填充），兼保留期起算点。
     */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    /**
     * 创建人 ID，兼批次归属隔离粒度。
     */
    @TableField(fill = FieldFill.INSERT)
    private Long createUserId;

    /**
     * 更新人 ID。
     */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updateUserId;

    /**
     * 保留字段，固定为 0；暂存行物理删除。
     */
    @TableField("is_deleted")
    private Integer deleted;

    /**
     * 是否已过有效期。
     *
     * @param now 当前时间
     * @return 截止时间早于当前时间时为 true
     */
    public boolean isExpiredAt(LocalDateTime now) {
        return expiresAt != null && expiresAt.isBefore(now);
    }
}
