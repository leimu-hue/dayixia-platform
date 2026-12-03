package com.dayixia.user.api.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 注入当前登录用户快照的参数注解。
 *
 * <p>参数类型为 {@link java.util.Optional} 时按可选注入，否则未登录抛未登录业务异常。
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface CurrentUser {
}
