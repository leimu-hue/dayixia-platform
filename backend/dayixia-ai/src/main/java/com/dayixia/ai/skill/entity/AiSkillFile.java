package com.dayixia.ai.skill.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 技能资源索引实体（ai_skill_file）。
 *
 * <p>资源行是「当前技能包」的快照，覆盖导入时在同一事务内物理替换，
 * 因此不使用 {@code @TableLogic}：逻辑删除会让旧行继续占用 {@code (skill_id, path)} 唯一索引。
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
