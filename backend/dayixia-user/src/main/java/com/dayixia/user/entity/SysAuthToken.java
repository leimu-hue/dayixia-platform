package com.dayixia.user.entity;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.dayixia.user.api.enums.AuthTokenStatus;
import com.dayixia.user.api.enums.RevokeReason;

import lombok.Getter;
import lombok.Setter;

/**
 * 登录刷新令牌表实体（sys_auth_token）。
 *
 * <p>只保存令牌摘要，不保存明文；一行代表一次签发，同一登录会话的多行由族标识关联。
 * 状态与作废原因以枚举承载，库值由 {@code @EnumValue} 映射；本表清理走物理删除，
 * {@code is_deleted} 恒为 0，读路径不以该列过滤。
 */
@Getter
@Setter
@TableName("sys_auth_token")
public class SysAuthToken {

    /** 主键 ID。 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属用户 ID（逻辑关联 sys_user.id）。 */
    private Long userId;

    /** 刷新令牌 SHA-256 摘要（64 位小写十六进制）。 */
    private String tokenHash;

    /** 轮换族标识（UUIDv4），同一次登录派生的令牌共用。 */
    private String familyId;

    /** 状态：ACTIVE-有效，REVOKED-已作废。 */
    private AuthTokenStatus status;

    /** 作废原因，未作废时为 {@link RevokeReason#NONE}（库中空串）。 */
    private RevokeReason revokeReason;

    /** 签发客户端 IP。 */
    private String clientIp;

    /** 签发客户端标识。 */
    private String userAgent;

    /** 过期时间。 */
    private LocalDateTime expireTime;

    /** 创建时间（持久层填充）。 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /** 更新时间（持久层填充）。 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    /** 创建人 ID（持久层填充；本表取所属用户 ID）。 */
    @TableField(fill = FieldFill.INSERT)
    private Long createUserId;

    /** 更新人 ID（持久层填充；本表取所属用户 ID）。 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updateUserId;

    /** 软删除标记：0-未删除，1-已删除；本表恒为 0。 */
    @TableField("is_deleted")
    private Integer deleted;

    /**
     * 是否已过期。
     *
     * @param now 判定基准时间
     * @return 过期时间为空或早于基准时间时为 true
     */
    public boolean isExpired(LocalDateTime now) {
        return expireTime == null || expireTime.isBefore(now);
    }

    /**
     * 是否有效（未作废）。
     *
     * @return 状态为有效时为 true
     */
    public boolean isActive() {
        return status != null && status.isActive();
    }
}
