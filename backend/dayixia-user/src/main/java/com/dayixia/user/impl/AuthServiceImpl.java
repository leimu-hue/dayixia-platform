package com.dayixia.user.impl;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dayixia.common.BusinessException;
import com.dayixia.common.ErrorCode;
import com.dayixia.user.api.AuthService;
import com.dayixia.user.api.CurrentUserContext;
import com.dayixia.user.api.model.LoginRequest;
import com.dayixia.user.api.model.LoginResultVO;
import com.dayixia.user.api.model.RegisterRequest;
import com.dayixia.user.api.enums.Role;
import com.dayixia.user.api.model.UserPrincipal;
import com.dayixia.user.converter.UserConverter;
import com.dayixia.user.entity.SysUser;
import com.dayixia.user.impl.security.JwtTokenProvider;
import com.dayixia.user.impl.security.TokenRevocationService;
import com.dayixia.user.mapper.UserMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 注册、登录与登出实现。
 *
 * <p>登录认证经认证管理器执行（用户名或邮箱统一识别 + 密码比对），
 * 认证链路直查数据库不走缓存；凭证签发复用登录链路。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    /** 邮箱唯一索引名，用于并发注册冲突时区分冲突字段。 */
    private static final String UNIQUE_KEY_EMAIL = "uk_email";

    private final AuthenticationManager authenticationManager;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider tokenProvider;
    private final CurrentUserContext currentUserContext;
    private final UserMapper userMapper;
    private final UserConverter userConverter;
    private final TokenRevocationService tokenRevocationService;

    @Override
    @Transactional
    public LoginResultVO register(RegisterRequest request) {
        SysUser user = userConverter.toEntity(request);
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setRole(Role.USER.code());
        user.setStatus(SysUser.STATUS_NORMAL);
        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException e) {
            throw duplicateKeyError(e);
        }
        log.info("User registered userId={} username={}", user.getId(), user.getUsername());
        return buildLoginResult(user);
    }

    @Override
    @Transactional
    public LoginResultVO login(LoginRequest request) {
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.account(), request.password()));
        } catch (BadCredentialsException | UsernameNotFoundException e) {
            // 账号不存在与密码错误合并为同一提示，防账号枚举
            throw new BusinessException(ErrorCode.LOGIN_FAILED, e);
        } catch (DisabledException e) {
            throw new BusinessException(ErrorCode.ACCOUNT_DISABLED, e);
        }
        SysUser user = userMapper.selectFullByAccount(request.account());
        if (user == null) {
            throw new BusinessException(ErrorCode.LOGIN_FAILED);
        }
        SysUser loginPatch = new SysUser();
        loginPatch.setId(user.getId());
        loginPatch.setLastLoginTime(LocalDateTime.now());
        userMapper.updateById(loginPatch);
        log.info("User login userId={} username={}", user.getId(), user.getUsername());
        return buildLoginResult(user);
    }

    @Override
    public void logout() {
        Optional<UserPrincipal> user = currentUserContext.find();
        if (user.isEmpty()) {
            // 免登录路径：未登录登出幂等返回
            log.info("Logout ignored, not logged in");
            return;
        }
        Long userId = user.get().id();
        Optional<String> tokenId = currentUserContext.currentTokenId();
        if (tokenId.isPresent()) {
            tokenRevocationService.revokeToken(tokenId.get());
        } else {
            // 存量凭证无唯一标识，按用户级撤销兜底（保守失效该用户全部凭证）
            tokenRevocationService.revokeUser(userId);
        }
        log.info("User logout userId={} tokenIdProvided={}", userId, tokenId.isPresent());
    }

    private LoginResultVO buildLoginResult(SysUser user) {
        UserPrincipal principal = new UserPrincipal(user.getId(), user.getUsername(), Role.ofCode(user.getRole()));
        return new LoginResultVO(
                tokenProvider.generate(principal),
                LoginResultVO.TOKEN_TYPE,
                tokenProvider.expireSeconds(),
                userConverter.toProfile(user));
    }

    private BusinessException duplicateKeyError(DuplicateKeyException cause) {
        // 唯一索引冲突按索引名区分冲突字段；不透出 SQL 细节
        String message = String.valueOf(cause.getMessage());
        if (message.contains(UNIQUE_KEY_EMAIL)) {
            return new BusinessException(ErrorCode.EMAIL_EXISTS, cause);
        }
        return new BusinessException(ErrorCode.USERNAME_EXISTS, cause);
    }
}
