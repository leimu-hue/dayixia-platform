package com.dayixia.user.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * 跨源访问白名单（dayixia.cors.*）。
 *
 * <p>默认空表示前后端同源部署，不注册跨源策略；非同源部署时逐条列出可信来源，并允许携带凭据。
 * 不使用通配来源：凭据类方案下通配来源会被浏览器拒绝，且等同放开任意站点。
 */
@ConfigurationProperties(prefix = "dayixia.cors")
public record CorsProperties(List<String> allowedOrigins) {

    public CorsProperties {
        allowedOrigins = allowedOrigins == null ? List.of() : List.copyOf(allowedOrigins);
    }

    /**
     * 白名单为空即同源部署。
     */
    public boolean isSameOrigin() {
        return allowedOrigins.isEmpty();
    }
}
