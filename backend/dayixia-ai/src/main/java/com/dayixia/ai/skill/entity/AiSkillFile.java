package com.dayixia.ai.skill.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 技能资源索引实体（ai_skill_file）。
 *
 * <p>资源行按技能版本归属；版本被清理时物理删除，不使用逻辑删除。
 */
@Getter
@Setter
@TableName("ai_skill_file")
public class AiSkillFile {

    /**
     * 主键 ID。
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 所属技能 ID。
     */
    private Long skillId;

    /**
     * 所属的不可变技能版本。
     */
    private Long versionId;

    /**
     * 相对技能根的路径，{@code /} 分隔，按二进制比较（区分大小写）。
     */
    private String path;

    /**
     * UTF-8 字节数。
     */
    private Integer size;

    /**
     * 内容摘要（SHA-256 小写十六进制）。
     */
    private String sha256;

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
     * 软删除标记；资源行固定为 0，不参与逻辑删除。
     */
    @TableField("is_deleted")
    private Integer deleted;
}
