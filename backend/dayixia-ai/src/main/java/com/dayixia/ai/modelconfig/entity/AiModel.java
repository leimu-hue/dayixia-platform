package com.dayixia.ai.modelconfig.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.common.enums.YesNo;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 模型表实体（ai_model）。
 *
 * <p>模态以逗号分隔字符串存储，由服务层规范化；温度与最大输出长度只对输出含文本的模型生效；
 * 所属通道创建后不可变更。状态与默认标记以枚举承载，库值由 {@code @EnumValue} 映射。
 */
@Getter
@Setter
@TableName("ai_model")
public class AiModel {

    /**
     * 主键 ID。
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 所属通道 ID，创建后不可变更。
     */
    private Long channelId;

    /**
     * 厂商模型标识（调用时传入的 model 名）。
     */
    private String modelKey;

    /**
     * 展示名。
     */
    private String displayName;

    /**
     * 输入模态，逗号分隔。
     */
    private String inputModalities;

    /**
     * 输出模态，逗号分隔。
     */
    private String outputModalities;

    /**
     * 温度，0.00–2.00。
     */
    private BigDecimal temperature;

    /**
     * 最大输出长度，0 表示使用模型默认上限。
     */
    private Integer maxTokens;

    /**
     * 模型支持的最大上下文 token 数，默认 262144。
     */
    private Integer contextWindowTokens;

    /**
     * 调用级扩展参数（JSON 文本），MySQL JSON 列经 JDBC 读取为字符串。
     */
    private String extParams;

    /**
     * 默认标记：YES-是，NO-否；全表至多一行为 YES。
     */
    @TableField("is_default")
    private YesNo isDefault;

    /**
     * 状态：ENABLED-启用，DISABLED-停用。
     */
    private EnabledStatus status;

    /**
     * 排序值，升序。
     */
    private Integer sort;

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
     * 是否为平台默认模型。
     *
     * @return 默认标记为是时为 true
     */
    public boolean isDefaultModel() {
        return isDefault != null && isDefault.isYes();
    }

    /**
     * 是否处于启用状态。
     *
     * @return 状态为启用时为 true
     */
    public boolean isEnabled() {
        return status != null && status.isEnabled();
    }
}
