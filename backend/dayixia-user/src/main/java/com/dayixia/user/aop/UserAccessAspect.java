package com.dayixia.user.aop;

import java.lang.reflect.Method;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;

import com.dayixia.common.BusinessException;
import com.dayixia.common.ErrorCode;
import com.dayixia.user.api.CurrentUserContext;
import com.dayixia.user.api.annotation.RequireLogin;
import com.dayixia.user.api.annotation.RequireRole;
import com.dayixia.user.api.model.UserPrincipal;

import lombok.RequiredArgsConstructor;

/**
 * 方法级鉴权切面：{@link RequireLogin} / {@link RequireRole} 的统一执行点。
 *
 * <p>仅做方法级兜底，与入口路径拦截共用 {@link CurrentUserContext} 契约，
 * 不重复实现校验逻辑；角色按登录态角色快照精确比对。
 * 注解从切点方法上读取：Spring AOP 对“或”连接的注解切点不支持多参数绑定，
 * 绑定形式会静默不拦截（已验证）。
 */
@Aspect
@Component
@RequiredArgsConstructor
public class UserAccessAspect {

    private final CurrentUserContext currentUserContext;

    /**
     * 登录与角色校验：标注任一注解的方法均要求登录，{@link RequireRole} 额外校验角色。
     *
     * @param joinPoint 被拦截方法
     * @return 原方法返回值
     * @throws BusinessException 未登录 / 无权限
     */
    @Around("@annotation(com.dayixia.user.api.annotation.RequireLogin)"
            + " || @annotation(com.dayixia.user.api.annotation.RequireRole)")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
        UserPrincipal principal = currentUserContext.require();
        RequireRole requireRole = resolveAnnotation(joinPoint);
        if (requireRole != null && requireRole.value() != principal.role()) {
            throw new BusinessException(ErrorCode.NO_PERMISSION);
        }
        return joinPoint.proceed();
    }

    private RequireRole resolveAnnotation(ProceedingJoinPoint joinPoint) {
        Method method = ((MethodSignature) joinPoint.getSignature()).getMethod();
        return method.getAnnotation(RequireRole.class);
    }
}
