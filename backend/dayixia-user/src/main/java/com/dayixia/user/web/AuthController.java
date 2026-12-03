package com.dayixia.user.web;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.dayixia.common.Result;
import com.dayixia.user.api.AuthService;
import com.dayixia.user.api.annotation.RequireLogin;
import com.dayixia.user.api.model.LoginRequest;
import com.dayixia.user.api.model.LoginResultVO;
import com.dayixia.user.api.model.RegisterRequest;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * 认证接口：注册、登录、登出。
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    /**
     * 注册（用户名 + 邮箱 + 密码），注册成功即自动登录。
     */
    @PostMapping("/register")
    public Result<LoginResultVO> register(@Valid @RequestBody RegisterRequest request) {
        return Result.ok(authService.register(request));
    }

    /**
     * 登录（用户名或邮箱 + 密码）。
     */
    @PostMapping("/login")
    public Result<LoginResultVO> login(@Valid @RequestBody LoginRequest request) {
        return Result.ok(authService.login(request));
    }

    /**
     * 登出：服务端不维护会话，客户端丢弃凭证。
     */
    @PostMapping("/logout")
    @RequireLogin
    public Result<Void> logout() {
        authService.logout();
        return Result.ok();
    }
}
