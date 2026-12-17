package com.dayixia.ai.skill.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.api.enums.SkillVersionStatus;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 技能不可变版本及编辑版本的持久化实体（ai_skill_version）。
 */
@Getter
@Setter
@TableName("ai_skill_version")
public class AiSkillVersion {

    /**
     * 版本主键。
     */
    @TableId(type = IdType.AUTO)
    private Long id;
    /**
     * 所属技能 ID。
     */
    private Long skillId;
    /**
     * 修订号；0 表示编辑版本。
     */
    private Integer revision;
    /**
     * 版本文件包的资源 ID。
     */
    private Long resourceId;
    /**
     * 整个技能包的摘要。
     */
    private String packageDigest;
    /**
     * 版本快照中的技能描述。
     */
    private String descriptionSnapshot;
    /**
     * 版本快照中的使用提示。
     */
    private String whenToUseSnapshot;
    /**
     * 版本快照中的 frontmatter 元数据 JSON。
     */
    private String metadataSnapshot;
    /**
     * 入口文件字节数。
     */
    private Integer entrySize;
    /**
     * 入口文件 SHA-256 摘要。
     */
    private String entrySha256;
    /**
     * 资源文件数，不含入口文件。
     */
    private Integer fileCount;
    /**
     * 入口文件与资源文件的总字节数。
     */
    private Integer totalSize;
    /**
     * 技能包来源类型。
     */
    private SkillSourceType sourceType;
    /**
     * 技能包来源地址。
     */
    private String sourceUrl;
    /**
     * 来源分支、标签或提交。
     */
    private String sourceRef;
    /**
     * 来源仓库内的技能路径。
     */
    private String sourcePath;
    /**
     * 版本发布状态。
     */
    private SkillVersionStatus publishStatus;
    /**
     * 编辑版本基于的已发布版本 ID。
     */
    private Long baseVersionId;
    /**
     * 发布时间。
     */
    private LocalDateTime publishedTime;
    /**
     * 发布操作人 ID。
     */
    private Long publishedUserId;
    /**
     * 发布说明。
     */
    private String publishNote;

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
     * 创建人 ID，由持久层填充。
     */
    @TableField(fill = FieldFill.INSERT)
    private Long createUserId;
    /**
     * 更新人 ID，由持久层填充。
     */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updateUserId;
    /**
     * 逻辑删除标记。
     */
    @TableField("is_deleted")
    @TableLogic
    private Integer deleted;
}
