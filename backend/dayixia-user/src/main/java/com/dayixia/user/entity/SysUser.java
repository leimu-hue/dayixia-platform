package com.dayixia.user.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.dayixia.user.api.enums.Role;
import com.dayixia.user.api.enums.UserStatus;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 账号表实体（sys_user）。
 *
 * <p>密码字段仅承载哈希，任何出参对象与缓存对象都不得映射该字段；
 * 角色与状态以枚举承载，库值由 {@code @EnumValue} 映射，不在业务代码中出现字面量。
 */
@Getter
@Setter
@TableName("sys_user")
public class SysUser {

    /**
     * 主键 ID。
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 用户名：3–32 位字母/数字/下划线，全局唯一。
     */
    private String username;

    /**
     * 邮箱：标准邮箱格式，全局唯一。
     */
    private String email;

    /**
     * 密码哈希（BCrypt，不可逆）。
     */
    private String password;

    /**
     * 昵称。
     */
    private String nickname;

    /**
     * 头像资源 ID，0 表示未设置。
     */
    private Long avatarResourceId;

    /**
     * 角色：user-普通用户，admin-管理员。
     */
    private Role role;

    /**
     * 状态：禁用、正常、待审核、已驳回。
     */
    private UserStatus status;

    /**
     * 最近一次审核驳回原因；审核通过时清空为空串。
     */
    private String rejectReason;

    /**
     * 最近登录时间。
     */
    private LocalDateTime lastLoginTime;

    /**
     * 账号令牌版本：用户级撤销时原子递增，访问令牌校验比较签发版本；初始为 0，不重置。
     */
    private Long authVersion;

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
     * 是否处于正常状态。
     *
     * @return 状态为正常时为 true
     */
    public boolean isNormal() {
        return status == UserStatus.NORMAL;
    }
}
