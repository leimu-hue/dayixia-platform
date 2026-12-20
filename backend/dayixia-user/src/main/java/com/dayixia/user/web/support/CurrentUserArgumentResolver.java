package com.dayixia.user.web.support;

import com.dayixia.common.annotation.CurrentUser;
import com.dayixia.user.api.CurrentUserContext;
import lombok.RequiredArgsConstructor;
import org.springframework.core.MethodParameter;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import java.util.Optional;

/**
 * {@link CurrentUser} 参数解析：按参数类型注入登录态（Optional 可选，Long 仅注入用户 ID，其余必需）。
 */
@Component
@RequiredArgsConstructor
public class CurrentUserArgumentResolver implements HandlerMethodArgumentResolver {

    private final CurrentUserContext currentUserContext;

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(CurrentUser.class);
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer container,
                                  NativeWebRequest request, WebDataBinderFactory factory) {
        if (parameter.getParameterType() == Optional.class) {
            return currentUserContext.find();
        }
        if (parameter.getParameterType() == Long.class) {
            return currentUserContext.require().id();
        }
        return currentUserContext.require();
    }
}
