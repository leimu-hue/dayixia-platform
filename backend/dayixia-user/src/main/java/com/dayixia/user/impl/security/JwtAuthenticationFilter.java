package com.dayixia.user.impl.security;

import java.io.IOException;
import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.dayixia.common.BusinessException;
import com.dayixia.user.api.model.UserPrincipal;
import com.dayixia.user.impl.model.TokenDetail;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 令牌解析过滤器：把请求头中的 Bearer 令牌解析为认证上下文。
 *
 * <p>令牌缺失或解析失败时只记录调试日志并放行过滤链，由路径规则判定是否 401；
 * 请求结束强制清理安全上下文，防线程复用串号。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    /** Bearer 令牌前缀。 */
    public static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenProvider tokenProvider;
    private final TokenRevocationService tokenRevocationService;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            resolveAuthentication(request);
            chain.doFilter(request, response);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private void resolveAuthentication(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            return;
        }
        try {
            TokenDetail detail = tokenProvider.parse(header.substring(BEARER_PREFIX.length()));
            UserPrincipal principal = detail.principal();
            if (tokenRevocationService.isRevoked(principal.id(), detail.tokenId(), detail.issuedAt())) {
                // 被撤销凭证不建立登录态，效果等同未登录；仅记调试日志，不记录令牌内容
                log.debug("Token revoked userId={} tokenId={}", principal.id(), detail.tokenId());
                return;
            }
            // 角色快照映射为 ROLE_ 前缀权限，供路径级角色校验使用
            List<SimpleGrantedAuthority> authorities =
                    List.of(new SimpleGrantedAuthority("ROLE_" + principal.role().code()));
            UsernamePasswordAuthenticationToken authentication =
                    UsernamePasswordAuthenticationToken.authenticated(principal, null, authorities);
            // 凭证细节随认证上下文透传，供登出等场景做凭证级撤销
            authentication.setDetails(detail);
            SecurityContextHolder.getContext().setAuthentication(authentication);
        } catch (BusinessException e) {
            log.debug("Token resolve failed errorCode={}", e.getErrorCode());
        }
    }
}
