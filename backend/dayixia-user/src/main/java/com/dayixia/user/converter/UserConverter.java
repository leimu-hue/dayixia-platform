package com.dayixia.user.converter;

import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.user.api.enums.Role;
import com.dayixia.user.api.model.AdminUserVO;
import com.dayixia.user.api.model.RegisterRequest;
import com.dayixia.user.api.model.UserProfileVO;
import com.dayixia.user.entity.SysUser;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;
import org.mapstruct.ReportingPolicy;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 账号实体与出入参对象转换（MapStruct）。
 *
 * <p>出参对象不承载密码字段，映射不会输出密码；注册请求转实体时密码、角色与状态
 * 由服务层写入，审计字段由持久层填充器维护。角色与状态在实体中是枚举，出参仍按
 * API 文档返回库值（{@code user}/{@code admin}、{@code 0/1}）。
 */
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface UserConverter {

    /**
     * 出参时间格式：yyyy-MM-dd HH:mm:ss。
     */
    DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /**
     * 实体转当前用户资料对象。
     *
     * @param user 账号实体
     * @return 资料对象；入参为 null 返回 null
     */
    @Mapping(target = "role", source = "role", qualifiedByName = "roleCode")
    @Mapping(target = "avatar", source = "avatarResourceId", qualifiedByName = "avatarUrl")
    UserProfileVO toProfile(SysUser user);

    /**
     * 实体转管理端用户概要对象。
     *
     * @param user 账号实体
     * @return 概要对象；入参为 null 返回 null
     */
    @Mapping(target = "role", source = "role", qualifiedByName = "roleCode")
    @Mapping(target = "avatar", source = "avatarResourceId", qualifiedByName = "avatarUrl")
    @Mapping(target = "status", source = "status", qualifiedByName = "statusCode")
    @Mapping(target = "lastLoginTime", source = "lastLoginTime", qualifiedByName = "formatTime")
    @Mapping(target = "createTime", source = "createTime", qualifiedByName = "formatTime")
    AdminUserVO toAdminUser(SysUser user);

    /**
     * 注册请求转账号实体（密码、角色、状态由服务层写入）。
     *
     * @param request 注册请求
     * @return 账号实体
     */
    @Mapping(target = "password", ignore = true)
    @Mapping(target = "role", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "lastLoginTime", ignore = true)
    SysUser toEntity(RegisterRequest request);

    @Named("formatTime")
    default String formatTime(LocalDateTime time) {
        return time == null ? "" : TIME_FORMATTER.format(time);
    }

    @Named("roleCode")
    default String roleCode(Role role) {
        return role == null ? null : role.code();
    }

    @Named("statusCode")
    default Integer statusCode(EnabledStatus status) {
        return status == null ? null : status.code();
    }

    @Named("avatarUrl")
    default String avatarUrl(Long resourceId) {
        return resourceId == null || resourceId <= 0 ? "" : "/api/files/avatars/" + resourceId;
    }
}
