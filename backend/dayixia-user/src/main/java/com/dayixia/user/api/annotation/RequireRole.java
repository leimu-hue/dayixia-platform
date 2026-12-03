package com.dayixia.user.api.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import com.dayixia.user.api.enums.Role;

/**
 * 方法级角色校验：要求当前登录用户具备指定角色，否则抛无权限业务异常。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RequireRole {

    /** 要求的最小角色。 */
    Role value();
}
