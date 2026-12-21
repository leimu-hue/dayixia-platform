package com.dayixia.user.impl;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.user.api.AuthService;
import com.dayixia.user.api.CurrentUserContext;
import com.dayixia.user.api.enums.RevokeReason;
import com.dayixia.user.api.enums.Role;
import com.dayixia.user.api.model.LoginRequest;
import com.dayixia.user.api.model.LoginSession;
import com.dayixia.user.api.model.RegisterRequest;
import com.dayixia.user.api.model.UserPrincipal;
import com.dayixia.user.converter.UserConverter;
import com.dayixia.user.domain.RotateResult;
import com.dayixia.user.entity.SysUser;
import com.dayixia.user.impl.security.login.LoginAttemptLimiter;
import com.dayixia.user.impl.security.token.JwtTokenProvider;
import com.dayixia.user.impl.security.token.RefreshTokenService;
import com.dayixia.user.impl.security.token.TokenRevocationService;
import com.dayixia.user.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * 注册、登录、续期与登出实现。
 *
 * <p>登录认证经认证管理器执行（用户名或邮箱统一识别 + 密码比对），认证链路直查数据库不走缓存；
 * 令牌对为「15 分钟访问令牌 + 30 天刷新令牌」，刷新令牌只以摘要入库、明文经 Cookie 下发。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final AuthenticationManager authenticationManager;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider tokenProvider;
    private final CurrentUserContext currentUserContext;
    private final UserMapper userMapper;
    private final UserConverter userConverter;
    private final TokenRevocationService tokenRevocationService;
    private final RefreshTokenService refreshTokenService;
    private final LoginAttemptLimiter loginAttemptLimiter;

    @Override
    @Transactional
    public LoginSession register(RegisterRequest request, String clientIp, String userAgent) {
        if (userMapper.existsByUsername(request.username())) {
            throw new BusinessException(ErrorCode.USERNAME_EXISTS);
        }
        if (userMapper.existsByEmail(request.email())) {
            throw new BusinessException(ErrorCode.EMAIL_EXISTS);
        }
        SysUser user = userConverter.toEntity(request);
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setRole(Role.USER);
        user.setStatus(EnabledStatus.ENABLED);
        user.setAuthVersion(0L);
        // 注册即登录：最近登录时间由应用写入，避免落到数据库默认值（库时区与 JVM 不一致时差 8 小时）
        user.setLastLoginTime(LocalDateTime.now());
        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException e) {
            // 预检查通过后仍冲突说明是并发注册，落到通用冲突码；不解析索引名，避免与表结构耦合
            throw new BusinessException(ErrorCode.DATA_CONFLICT, e);
        }
        log.info("User registered userId={} username={}", user.getId(), user.getUsername());
        return issueSession(user, clientIp, userAgent);
    }

    /**
     * 登录。方法开事务会让限流计数随认证失败一起回滚（缓存写入延迟到事务提交后执行），
     * 因此这里不开事务：写操作只有一次最近登录时间更新，无需事务包裹。
     */
    @Override
    public LoginSession login(LoginRequest request, String clientIp, String userAgent) {
        loginAttemptLimiter.assertAllowed(request.account(), clientIp);
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.account(), request.password()));
        } catch (BadCredentialsException | UsernameNotFoundException e) {
            // 账号不存在与密码错误合并为同一提示，防账号枚举
            loginAttemptLimiter.recordFailure(request.account(), clientIp);
            throw new BusinessException(ErrorCode.LOGIN_FAILED, e);
        } catch (DisabledException e) {
            // 禁用账号不计数，避免管理员误锁
            throw new BusinessException(ErrorCode.ACCOUNT_DISABLED, e);
        }
        SysUser user = userMapper.selectFullByAccount(request.account());
        if (user == null) {
            throw new BusinessException(ErrorCode.LOGIN_FAILED);
        }
        userMapper.updateLastLogin(user.getId(), LocalDateTime.now());
        LoginSession session = issueSession(user, clientIp, userAgent);
        loginAttemptLimiter.clear(request.account(), clientIp);
        log.info("User login userId={} username={}", user.getId(), user.getUsername());
        return session;
    }

    @Override
    public LoginSession refresh(String refreshToken, String clientIp, String userAgent) {
        RotateResult rotated = refreshTokenService.rotate(refreshToken, clientIp, userAgent);
        SysUser user = rotated.user();
        String accessToken = tokenProvider.generate(toPrincipal(user), authVersionOf(user));
        return new LoginSession(userConverter.toProfile(user), accessToken, rotated.newRefreshToken());
    }

    @Override
    public void logout(String refreshToken) {
        Optional<UserPrincipal> currentUser = currentUserContext.find();
        Optional<String> tokenId = currentUserContext.currentTokenId();
        Long userId = currentUser.map(UserPrincipal::id).orElse(null);
        if (currentUser.isPresent()) {
            tokenRevocationService.revokeToken(tokenId.orElseThrow(
                    () -> new IllegalStateException("Authenticated request is missing its token id")));
        }
        // 刷新令牌按族作废：命中 Cookie 中的刷新令牌即整族失效，查不到再按用户兜底
        boolean familyRevoked = refreshTokenService.revokeByRawToken(refreshToken, RevokeReason.LOGOUT);
        if (!familyRevoked && userId != null) {
            refreshTokenService.revokeAllByUser(userId, RevokeReason.LOGOUT);
        }
        log.info("User logout userId={} tokenIdProvided={} familyRevoked={}",
                userId, tokenId.isPresent(), familyRevoked);
    }

    private LoginSession issueSession(SysUser user, String clientIp, String userAgent) {
        String accessToken = tokenProvider.generate(toPrincipal(user), authVersionOf(user));
        String refreshToken = refreshTokenService.issue(user.getId(), clientIp, userAgent);
        return new LoginSession(userConverter.toProfile(user), accessToken, refreshToken);
    }

    private long authVersionOf(SysUser user) {
        return user.getAuthVersion() == null ? 0L : user.getAuthVersion();
    }

    private UserPrincipal toPrincipal(SysUser user) {
        return new UserPrincipal(user.getId(), user.getUsername(), user.getRole());
    }
}
