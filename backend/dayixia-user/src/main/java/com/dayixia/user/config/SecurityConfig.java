package com.dayixia.user.config;

import java.io.IOException;
import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.dayixia.common.BusinessException;
import com.dayixia.common.ErrorCode;
import com.dayixia.user.api.enums.Role;
import com.dayixia.user.impl.security.login.DomainUserDetailsService;
import com.dayixia.user.impl.security.request.CsrfCookieFilter;
import com.dayixia.user.impl.security.request.JwtAuthenticationFilter;
import com.dayixia.user.impl.security.request.SecurityErrorWriter;
import com.dayixia.user.impl.security.token.JwtTokenProvider;
import com.dayixia.user.impl.security.token.TokenDetail;
import com.dayixia.user.impl.security.token.TokenRevocationService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 安全配置：过滤链、路径规则、跨站校验与 401 / 403 统一 JSON 输出。
 *
 * <p>无状态会话（令牌存 HttpOnly Cookie），会话本身不建服务端状态；跨站请求伪造防护由
 * {@link CsrfCookieFilter} 以双提交式校验承担（服务端下发校验 Cookie，写请求回传同名请求头，
 * 缺失或不匹配即 403）。鉴权只在本处按访问路径统一裁决，业务代码零侵入。
 *
 * <p>跨源访问默认不开放（生产同源部署）；仅当 {@code dayixia.cors.allowed-origins} 非空时按白名单放行。
 */
@Slf4j
@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final CsrfCookieFilter csrfCookieFilter;
    private final JwtTokenProvider jwtTokenProvider;
    private final TokenRevocationService tokenRevocationService;
    private final SecurityErrorWriter securityErrorWriter;
    private final CorsProperties corsProperties;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(DomainUserDetailsService userDetailsService,
                                                       PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(provider);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        // 同源部署不注册跨源策略；白名单非空时才按可信来源逐条放行，并允许携带凭据（Cookie）
        if (!corsProperties.isSameOrigin()) {
            http.cors(cors -> cors.configurationSource(corsConfigurationSource()));
        }
        // 跨站校验由 CsrfCookieFilter 统一处理：框架内置 CSRF 在无状态会话下会每次响应轮换校验值，
        // 与「前端读 Cookie 再发请求」存在错配窗口，故关闭内置实现、由专用过滤器承担双提交式校验
        http.csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // 认证入口匿名放行，路径与跨站校验豁免共用同一份清单
                        .requestMatchers(CsrfCookieFilter.CSRF_EXEMPT_PATHS.toArray(String[]::new)).permitAll()
                        // 登出匿名可访问，但要求跨站校验头（前端已统一携带），避免被动登出
                        .requestMatchers("/api/auth/logout").permitAll()
                        // 头像图片标签无法携带凭据，只放行读取具体路径
                        .requestMatchers("/api/files/avatars/*").permitAll()
                        // 探活端点由编排层与负载均衡匿名调用；只暴露健康与信息，明细不返回
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers("/api/admin/**").hasRole(Role.ADMIN.code())
                        .anyRequest().authenticated())
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(this::handleUnauthorized)
                        .accessDeniedHandler(this::handleForbidden))
                .addFilterBefore(csrfCookieFilter, SecurityContextHolderFilter.class)
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /**
     * 跨源白名单非空时的策略：只放行列出的来源，允许携带凭据（Cookie），预检结果缓存一小时。
     */
    private CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(corsProperties.allowedOrigins());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    private void handleUnauthorized(HttpServletRequest request, HttpServletResponse response,
                                    AuthenticationException e) throws IOException {
        securityErrorWriter.write(response, resolveUnauthorizedCode(request));
    }

    private void handleForbidden(HttpServletRequest request, HttpServletResponse response,
                                 AccessDeniedException e) throws IOException {
        log.warn("Access denied path={} errorCode={}", request.getRequestURI(), ErrorCode.NO_PERMISSION);
        securityErrorWriter.write(response, ErrorCode.NO_PERMISSION);
    }

    /**
     * 过滤链 401 响应区分“未登录 / 登录已过期 / 登录已失效”：重新解析与撤销判定仅发生在错误路径上。
     */
    ErrorCode resolveUnauthorizedCode(HttpServletRequest request) {
        String token = JwtAuthenticationFilter.resolveToken(request);
        if (token == null) {
            return ErrorCode.NOT_LOGGED_IN;
        }
        try {
            TokenDetail detail = jwtTokenProvider.parse(token);
            if (tokenRevocationService.isRevoked(detail.principal().id(), detail.tokenId(), detail.issuedAt())) {
                return ErrorCode.TOKEN_REVOKED;
            }
        } catch (BusinessException e) {
            return e.getErrorCode();
        }
        return ErrorCode.NOT_LOGGED_IN;
    }
}
