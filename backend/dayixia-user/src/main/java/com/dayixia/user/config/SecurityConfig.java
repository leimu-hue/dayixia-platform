package com.dayixia.user.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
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

import com.dayixia.common.BusinessException;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.Result;
import com.dayixia.user.api.enums.Role;
import com.dayixia.user.impl.model.TokenDetail;
import com.dayixia.user.impl.security.DomainUserDetailsService;
import com.dayixia.user.impl.security.JwtAuthenticationFilter;
import com.dayixia.user.impl.security.JwtTokenProvider;
import com.dayixia.user.impl.security.TokenRevocationService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.ObjectMapper;

/**
 * 安全配置：过滤链、路径规则与 401 / 403 统一 JSON 输出。
 *
 * <p>无状态会话（JWT 令牌）+ 关闭 CSRF（无 Cookie 会话场景）；
 * 路径级拦截与方法级切面共用同一登录态契约，业务代码零侵入。
 */
@Slf4j
@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final JwtTokenProvider jwtTokenProvider;
    private final TokenRevocationService tokenRevocationService;
    private final MessageSource messageSource;
    private final ObjectMapper objectMapper;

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
        http.csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/auth/**", "/api/files/**").permitAll()
                        .requestMatchers("/api/admin/**").hasRole(Role.ADMIN.code())
                        .anyRequest().authenticated())
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(this::handleUnauthorized)
                        .accessDeniedHandler(this::handleForbidden))
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    private void handleUnauthorized(HttpServletRequest request, HttpServletResponse response,
                                    AuthenticationException e) throws IOException {
        writeError(response, resolveUnauthorizedCode(request));
    }

    private void handleForbidden(HttpServletRequest request, HttpServletResponse response,
                                 AccessDeniedException e) throws IOException {
        log.warn("Access denied path={} errorCode={}", request.getRequestURI(), ErrorCode.NO_PERMISSION);
        writeError(response, ErrorCode.NO_PERMISSION);
    }

    /**
     * 过滤链 401 响应区分“未登录 / 登录已过期 / 登录已失效”：重新解析与撤销判定仅发生在错误路径上。
     */
    ErrorCode resolveUnauthorizedCode(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith(JwtAuthenticationFilter.BEARER_PREFIX)) {
            return ErrorCode.NOT_LOGGED_IN;
        }
        try {
            TokenDetail detail = jwtTokenProvider.parse(header.substring(JwtAuthenticationFilter.BEARER_PREFIX.length()));
            if (tokenRevocationService.isRevoked(detail.principal().id(), detail.tokenId(), detail.issuedAt())) {
                return ErrorCode.TOKEN_REVOKED;
            }
        } catch (BusinessException e) {
            return e.getErrorCode();
        }
        return ErrorCode.NOT_LOGGED_IN;
    }

    private void writeError(HttpServletResponse response, ErrorCode errorCode) throws IOException {
        String message = messageSource.getMessage(errorCode.name(), null, errorCode.name(),
                LocaleContextHolder.getLocale());
        response.setStatus(errorCode.getHttpStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(objectMapper.writeValueAsString(Result.error(errorCode, message)));
    }
}
