package com.dayixia.ai.skill.staging.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.dayixia.ai.skill.api.enums.SkillBatchItemStatus;
import com.dayixia.ai.skill.api.enums.SkillCandidateStatus;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 技能导入暂存候选实体（ai_skill_import_candidate）。
 *
 * <p>全量候选都入索引，单页上限只影响返回切片；提交时先按 {@code (batch_id, root_path)} 校验归属，
 * 再按 {@code source_path} 把「来源内完整技能目录」原样写入正式技能记录，供重新同步定位。
 * {@code last_result} / {@code last_error_code} 支撑部分成功批次刷新页面后定位失败项。
 */
@Getter
@Setter
@TableName("ai_skill_import_candidate")
public class AiSkillImportCandidate {

    /**
     * 主键 ID，候选分页按此列稳定排序。
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 所属批次标识。
     */
    private String batchId;

    /**
     * 技能根相对路径（{@code /} 分隔、区分大小写）；根级技能为空串。
     */
    private String rootPath;

    /**
     * 来源内完整技能目录：剥掉单层包装目录后、未裁剪批次扫描根；根级技能为空串。
     */
    private String sourcePath;

    /**
     * 说明文件解析出的技能名称；解析失败为空串。
     */
    private String skillName;

    /**
     * 该技能目录内允许导入的非锚点文件数。
     */
    private Integer fileCount;

    /**
     * 候选项解析状态。
     */
    private SkillCandidateStatus status;

    /**
     * 候选状态的技术说明，不承载国际化文案。
     */
    private String message;

    /**
     * 最近一次提交结果；{@code NONE} 表示未提交。
     */
    private SkillBatchItemStatus lastResult;

    /**
     * 最近一次提交失败码；成功为 0。
     */
    private Integer lastErrorCode;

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
     * 创建人 ID。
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
}
