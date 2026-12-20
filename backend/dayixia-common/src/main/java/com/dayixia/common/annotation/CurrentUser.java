package com.dayixia.common.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 注入当前登录用户的参数注解。
 *
 * <p>参数类型为 {@link java.util.Optional} 时按可选注入，否则未登录抛未登录业务异常；
 * 参数类型为 {@link Long} 时只注入当前登录用户 ID。
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface CurrentUser {
}
