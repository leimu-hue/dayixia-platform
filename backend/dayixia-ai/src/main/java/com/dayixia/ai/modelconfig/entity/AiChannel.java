package com.dayixia.ai.modelconfig.entity;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.dayixia.ai.modelconfig.api.enums.ModelProtocol;
import com.dayixia.common.enums.EnabledStatus;

import lombok.Getter;
import lombok.Setter;

/**
 * 接入通道表实体（ai_channel）。
 *
 * <p>通道是「协议 + Base URL + 密钥」的组合，同一品牌可按不同 Key / 接入点建多条通道；
 * 密钥只以密文形态保存，实体不得进入任何出参或日志。协议与状态以枚举承载，
 * 库值由 {@code @EnumValue} 映射。
 */
@Getter
@Setter
@TableName("ai_channel")
public class AiChannel {

    /** 主键 ID。 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 厂商 / 品牌，仅用于展示分组。 */
    private String brand;

    /** 通道名称，全局唯一。 */
    private String name;

    /** 协议：OPENAI_COMPATIBLE。 */
    private ModelProtocol protocol;

    /** 接口基址，末尾不保留斜杠。 */
    private String baseUrl;

    /** API Key 密文（AES-256-GCM，Base64，含 12 字节 IV）。 */
    private String apiKeyCipher;

    /** 连接 / 协议级扩展参数（JSON 文本），MySQL JSON 列经 JDBC 读取为字符串。 */
    private String extParams;

    /** 状态：ENABLED-启用，DISABLED-停用。 */
    private EnabledStatus status;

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
     * 是否已配置 API Key：只看密文是否非空，不解密。
     *
     * @return 密文存在且非空白时为 true
     */
    public boolean isApiKeyConfigured() {
        return apiKeyCipher != null && !apiKeyCipher.isBlank();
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
