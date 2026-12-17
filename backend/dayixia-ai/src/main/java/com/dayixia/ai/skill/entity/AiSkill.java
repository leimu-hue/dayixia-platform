package com.dayixia.ai.skill.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.common.enums.EnabledStatus;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 技能表实体（ai_skill）。
 *
 * <p>只保存元数据与文件索引：{@code SKILL.md} 正文与资源内容通过资源 ID 读取。
 * 生成列 {@code active_name} 只用于「未删除记录名称唯一」，不映射、不读写。
 */
@Getter
@Setter
@TableName("ai_skill")
public class AiSkill {

    /**
     * 主键 ID。
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 技能名称，kebab-case，创建后不可修改。
     */
    private String name;

    /**
     * 路由描述，目录渲染时按配置截断。
     */
    private String description;

    /**
     * 使用提示，仅管理台展示。
     */
    private String whenToUse;

    /**
     * frontmatter 元数据（JSON 文本），MySQL JSON 列经 JDBC 读取为字符串。
     */
    private String metadata;

    /**
     * 状态：ENABLED-启用，DISABLED-停用。
     */
    private EnabledStatus status;

    /**
     * 排序值，升序。
     */
    private Integer sort;

    /**
     * 来源类型：UPLOAD / GITHUB / URL。
     */
    private SkillSourceType sourceType;

    /**
     * 来源地址（只含 scheme + host + path，不含查询串）；上传为空串。
     */
    private String sourceUrl;

    /**
     * 实际分支 / 标签 / 提交，供重新同步；上传为空串。
     */
    private String sourceRef;

    /**
     * 仓库内子路径；无则为空串。
     */
    private String sourcePath;

    /**
     * 包摘要（SHA-256 小写十六进制），只覆盖不可编辑内容。
     */
    private String packageDigest;

    /**
     * 当前不可变技能版本的文件资源 ID。
     */
    private Long resourceId;

    /**
     * 入口文件 {@code SKILL.md} 的 UTF-8 字节数。
     */
    private Integer entrySize;

    /**
     * 入口文件内容摘要。
     */
    private String entrySha256;

    /**
     * 资源文件数（不含 {@code SKILL.md}）。
     */
    private Integer fileCount;

    /**
     * 入口与资源的总字节数。
     */
    private Integer totalSize;

    /**
     * 覆盖导入版本号，从 1 开始。
     */
    private Integer revision;

    /**
     * 当前已发布版本 ID；0 表示技能尚未发布。
     */
    private Long currentVersionId;

    @TableField(exist = false)
    private Long editVersionId;

    /**
     * 创建时间（持久层填充）。
     */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /**
     * 更新时间（持久层填充）。
     */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    /**
     * 创建人 ID（持久层填充，无登录态记 0）。
     */
    @TableField(fill = FieldFill.INSERT)
    private Long createUserId;

    /**
     * 更新人 ID（持久层填充，无登录态记 0）。
     */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updateUserId;

    /**
     * 软删除标记：0-未删除，1-已删除。
     */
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

    /**
     * 是否可重新同步：远程来源且保存了来源地址。
     *
     * @return 可同步时为 true
     */
    public boolean isResyncable() {
        return sourceType != null && sourceType.isRemote() && sourceUrl != null && !sourceUrl.isBlank();
    }
}
