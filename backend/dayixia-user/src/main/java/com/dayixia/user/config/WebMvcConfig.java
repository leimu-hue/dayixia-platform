package com.dayixia.user.config;

import java.util.List;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.dayixia.user.api.annotation.CurrentUser;
import com.dayixia.user.web.support.CurrentUserArgumentResolver;

import lombok.RequiredArgsConstructor;

/**
 * Web MVC 配置：注册 {@link CurrentUser} 参数解析器。
 */
@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final CurrentUserArgumentResolver currentUserArgumentResolver;

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(currentUserArgumentResolver);
    }
}
