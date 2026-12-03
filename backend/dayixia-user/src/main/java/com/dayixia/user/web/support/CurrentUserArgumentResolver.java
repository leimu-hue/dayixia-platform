package com.dayixia.user.web.support;

import java.util.Optional;

import org.springframework.core.MethodParameter;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import com.dayixia.user.api.CurrentUserContext;
import com.dayixia.user.api.annotation.CurrentUser;

import lombok.RequiredArgsConstructor;

/**
 * {@link CurrentUser} 参数解析：按参数可空性注入登录态快照（Optional 可选，其余必需）。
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
        return currentUserContext.require();
    }
}
