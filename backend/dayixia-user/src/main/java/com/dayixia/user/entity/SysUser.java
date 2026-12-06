package com.dayixia.user.entity;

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
 * 账号表实体（sys_user）。
 *
 * <p>密码字段仅承载哈希，任何出参对象与缓存对象都不得映射该字段。
 */
@Getter
@Setter
@TableName("sys_user")
public class SysUser {

    /** 状态：禁用。 */
    public static final int STATUS_DISABLED = 0;

    /** 状态：正常。 */
    public static final int STATUS_NORMAL = 1;

    /** 主键 ID。 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 用户名：3–32 位字母/数字/下划线，全局唯一。 */
    private String username;

    /** 邮箱：标准邮箱格式，全局唯一。 */
    private String email;

    /** 密码哈希（BCrypt，不可逆）。 */
    private String password;

    /** 昵称。 */
    private String nickname;

    /** 头像 URL，空串表示未设置。 */
    private String avatar;

    /** 角色：user-普通用户，admin-管理员。 */
    private String role;

    /** 状态：0-禁用，1-正常。 */
    private Integer status;

    /** 最近登录时间。 */
    private LocalDateTime lastLoginTime;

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
     * 是否处于正常状态（未被禁用）。
     *
     * @return 状态为正常时为 true
     */
    public boolean isNormal() {
        return Integer.valueOf(STATUS_NORMAL).equals(status);
    }
}
