package com.dayixia.user.web;

import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.dayixia.common.Result;
import com.dayixia.user.api.AuthService;
import com.dayixia.user.api.model.LoginRequest;
import com.dayixia.user.api.model.LoginResultVO;
import com.dayixia.user.api.model.LoginSession;
import com.dayixia.user.api.model.RegisterRequest;
import com.dayixia.user.impl.security.request.TokenCookieWriter;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * 认证接口：注册、登录、续期、登出。
 *
 * <p>令牌经 HttpOnly Cookie 下发与清理，响应体只回用户资料；客户端来源信息（地址、标识）
 * 由服务端从请求上下文读取，不由调用方提交。
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final TokenCookieWriter tokenCookieWriter;

    /**
     * 注册（用户名 + 邮箱 + 密码），注册成功即自动登录。
     */
    @PostMapping("/register")
    public Result<LoginResultVO> register(@Valid @RequestBody RegisterRequest request,
                                          HttpServletRequest httpRequest,
                                          HttpServletResponse httpResponse) {
        LoginSession session = authService.register(request, clientIp(httpRequest), userAgent(httpRequest));
        return respondWithCookies(session, httpResponse);
    }

    /**
     * 登录（用户名或邮箱 + 密码）。
     */
    @PostMapping("/login")
    public Result<LoginResultVO> login(@Valid @RequestBody LoginRequest request,
                                       HttpServletRequest httpRequest,
                                       HttpServletResponse httpResponse) {
        LoginSession session = authService.login(request, clientIp(httpRequest), userAgent(httpRequest));
        return respondWithCookies(session, httpResponse);
    }

    /**
     * 续期：刷新令牌取自 Cookie，成功后重写令牌对并重放原请求。
     */
    @PostMapping("/refresh")
    public Result<LoginResultVO> refresh(@CookieValue(name = TokenCookieWriter.REFRESH_COOKIE_NAME,
                                                      required = false) String refreshToken,
                                         HttpServletRequest httpRequest,
                                         HttpServletResponse httpResponse) {
        LoginSession session = authService.refresh(refreshToken, clientIp(httpRequest), userAgent(httpRequest));
        return respondWithCookies(session, httpResponse);
    }

    /**
     * 登出：撤销当前令牌族并清除 Cookie；未登录时幂等返回。
     */
    @PostMapping("/logout")
    public Result<Void> logout(@CookieValue(name = TokenCookieWriter.REFRESH_COOKIE_NAME,
                                           required = false) String refreshToken,
                               HttpServletRequest httpRequest,
                               HttpServletResponse httpResponse) {
        authService.logout(refreshToken);
        tokenCookieWriter.clearPair(httpRequest, httpResponse);
        return Result.ok();
    }

    /** 令牌只经 Cookie 下发：写双令牌 Cookie，响应体只回用户资料。 */
    private Result<LoginResultVO> respondWithCookies(LoginSession session, HttpServletResponse response) {
        tokenCookieWriter.writePair(response, session.accessToken(), session.refreshToken());
        return Result.ok(new LoginResultVO(session.user()));
    }

    private static String clientIp(HttpServletRequest request) {
        return request.getRemoteAddr();
    }

    private static String userAgent(HttpServletRequest request) {
        return request.getHeader(HttpHeaders.USER_AGENT);
    }
}
