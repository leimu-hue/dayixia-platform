package com.dayixia.ai.modelconfig.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/**
 * 模型表实体（ai_model）。
 *
 * <p>模态以逗号分隔字符串存储，由服务层规范化；温度与最大输出长度只对输出含文本的模型生效；
 * 所属通道创建后不可变更。
 */
@Getter
@Setter
@TableName("ai_model")
public class AiModel {

    /** 状态：停用。 */
    public static final int STATUS_DISABLED = 0;

    /** 状态：启用。 */
    public static final int STATUS_ENABLED = 1;

    /** 默认标记：否。 */
    public static final int DEFAULT_NO = 0;

    /** 默认标记：是。 */
    public static final int DEFAULT_YES = 1;

    /** 主键 ID。 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属通道 ID，创建后不可变更。 */
    private Long channelId;

    /** 厂商模型标识（调用时传入的 model 名）。 */
    private String modelKey;

    /** 展示名。 */
    private String displayName;

    /** 输入模态，逗号分隔。 */
    private String inputModalities;

    /** 输出模态，逗号分隔。 */
    private String outputModalities;

    /** 温度，0.00–2.00。 */
    private BigDecimal temperature;

    /** 最大输出长度，0 表示使用模型默认上限。 */
    private Integer maxTokens;

    /** 调用级扩展参数（JSON 文本），MySQL JSON 列经 JDBC 读取为字符串。 */
    private String extParams;

    /** 默认标记：0-否，1-是；全表至多一行为 1。 */
    @TableField("is_default")
    private Integer isDefault;

    /** 状态：0-停用，1-启用。 */
    private Integer status;

    /** 排序值，升序。 */
    private Integer sort;

    /** 创建时间（持久层填充）。 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /** 更新时间（持久层填充）。 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    /** 创建人 ID（持久层填充，无登录态记 0）。 */
    @TableField(fill = FieldFill.INSERT)
    private Long createUserId;

    /** 更新人 ID（持久层填充，无登录态记 0）。 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updateUserId;

    /** 软删除标记：0-未删除，1-已删除。 */
    @TableField("is_deleted")
    @TableLogic
    private Integer deleted;

    /**
     * 是否为平台默认模型。
     *
     * @return 默认标记为 1 时为 true
     */
    public boolean isDefaultModel() {
        return Integer.valueOf(DEFAULT_YES).equals(isDefault);
    }

    /**
     * 是否处于启用状态。
     *
     * @return 状态为启用时为 true
     */
    public boolean isEnabled() {
        return Integer.valueOf(STATUS_ENABLED).equals(status);
    }
}
