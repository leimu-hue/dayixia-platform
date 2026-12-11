package com.dayixia.ai.channel.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.dayixia.ai.channel.api.enums.ChannelType;
import com.dayixia.common.enums.EnabledStatus;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 渠道账号表实体（ai_channel_account）。
 *
 * <p>凭证只以密文形态保存；实体不进入任何出参，也不在日志中输出。
 * 是否已配置凭证由查询派生列回填，列表 / 详情查询不读取密文本体。
 */
@Getter
@Setter
@TableName("ai_channel_account")
public class AiChannelAccount {

    /**
     * 主键 ID。
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 渠道类型：PLATFORM / QQ。
     */
    private ChannelType channelType;

    /**
     * 渠道内账号标识，创建后不可修改。
     */
    private String accountKey;

    /**
     * 展示名称。
     */
    private String displayName;

    /**
     * 状态：ENABLED-启用，DISABLED-停用。
     */
    private EnabledStatus status;

    /**
     * 渠道凭证密文（AES-256-GCM，Base64）。
     */
    private String credentialCipher;

    /**
     * 渠道扩展参数 JSON 文本。
     */
    private String extParams;

    /**
     * 展示排序，升序。
     */
    private Integer sort;

    /**
     * 查询派生列：凭证是否已配置，不落库。
     */
    @TableField(exist = false)
    private Boolean credentialConfigured;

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
     * 是否已配置凭证：只看派生列，不解密。
     *
     * @return 派生列标记为已配置时为 true
     */
    public boolean isCredentialConfigured() {
        if (Boolean.TRUE.equals(credentialConfigured)) {
            return true;
        }
        return credentialCipher != null && !credentialCipher.isBlank();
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
