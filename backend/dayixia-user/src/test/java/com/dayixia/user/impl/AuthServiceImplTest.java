package com.dayixia.user.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.dayixia.common.BusinessException;
import com.dayixia.common.ErrorCode;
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

/**
 * 注册、登录与登出行为测试（对应测试计划 2.1 / 2.2）。
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    private static final String RAW_PASSWORD = "abc12345";
    private static final String ENCODED_PASSWORD = "$2a$10$encodedhash";

    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtTokenProvider tokenProvider;
    @Mock
    private CurrentUserContext currentUserContext;
    @Mock
    private UserMapper userMapper;
    @Mock
    private TokenRevocationService tokenRevocationService;

    private final UserConverter userConverter = Mappers.getMapper(UserConverter.class);

    private AuthServiceImpl authService;

    @BeforeEach
    void setUp() {
        authService = new AuthServiceImpl(authenticationManager, passwordEncoder, tokenProvider,
                currentUserContext, userMapper, userConverter, tokenRevocationService);
    }

    @Test
    void register_createsAccountAndAutoLogin() {
        RegisterRequest request = new RegisterRequest("dayixia_001", "dayixia@example.com", RAW_PASSWORD);
        when(passwordEncoder.encode(RAW_PASSWORD)).thenReturn(ENCODED_PASSWORD);
        when(userMapper.insert(any(SysUser.class))).thenAnswer(invocation -> {
            SysUser inserted = invocation.getArgument(0);
            inserted.setId(1L);
            return 1;
        });
        when(tokenProvider.generate(any(UserPrincipal.class))).thenReturn("token-1");
        when(tokenProvider.expireSeconds()).thenReturn(7200L);

        LoginResultVO result = authService.register(request);

        assertThat(result.accessToken()).isEqualTo("token-1");
        assertThat(result.tokenType()).isEqualTo(LoginResultVO.TOKEN_TYPE);
        assertThat(result.expiresIn()).isEqualTo(7200L);
        assertThat(result.user().username()).isEqualTo("dayixia_001");
        assertThat(result.user().email()).isEqualTo("dayixia@example.com");
        assertThat(result.user().role()).isEqualTo(Role.USER.code());

        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(userMapper).insert(captor.capture());
        SysUser inserted = captor.getValue();
        assertThat(inserted.getPassword()).isEqualTo(ENCODED_PASSWORD);
        assertThat(inserted.getPassword()).isNotEqualTo(RAW_PASSWORD);
        assertThat(inserted.getRole()).isEqualTo(Role.USER.code());
        assertThat(inserted.getStatus()).isEqualTo(SysUser.STATUS_NORMAL);
    }

    @Test
    void register_usernameConflict_mapsToUsernameExists() {
        RegisterRequest request = new RegisterRequest("dayixia_001", "dayixia@example.com", RAW_PASSWORD);
        when(userMapper.insert(any(SysUser.class)))
                .thenThrow(new DuplicateKeyException("Duplicate entry 'dayixia_001' for key 'sys_user.uk_username'"));

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.USERNAME_EXISTS));
    }

    @Test
    void register_emailConflict_mapsToEmailExists() {
        RegisterRequest request = new RegisterRequest("dayixia_001", "dayixia@example.com", RAW_PASSWORD);
        when(userMapper.insert(any(SysUser.class)))
                .thenThrow(new DuplicateKeyException("Duplicate entry 'dayixia@example.com' for key 'sys_user.uk_email'"));

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.EMAIL_EXISTS));
    }

    @Test
    void login_returnsTokenAndUpdatesLastLoginTime() {
        SysUser user = existingUser();
        when(userMapper.selectFullByAccount("dayixia_001")).thenReturn(user);
        when(userMapper.updateById(any(SysUser.class))).thenReturn(1);
        when(tokenProvider.generate(any(UserPrincipal.class))).thenReturn("token-2");
        when(tokenProvider.expireSeconds()).thenReturn(7200L);

        LoginResultVO result = authService.login(new LoginRequest("dayixia_001", RAW_PASSWORD));

        verify(authenticationManager).authenticate(any(UsernamePasswordAuthenticationToken.class));
        assertThat(result.accessToken()).isEqualTo("token-2");
        assertThat(result.user().id()).isEqualTo(1L);
        assertThat(result.user().role()).isEqualTo(Role.USER.code());

        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(userMapper).updateById(captor.capture());
        assertThat(captor.getValue().getId()).isEqualTo(1L);
        assertThat(captor.getValue().getLastLoginTime()).isBeforeOrEqualTo(LocalDateTime.now());
    }

    @Test
    void login_withEmail_succeeds() {
        when(userMapper.selectFullByAccount("dayixia@example.com")).thenReturn(existingUser());
        when(userMapper.updateById(any(SysUser.class))).thenReturn(1);
        when(tokenProvider.generate(any(UserPrincipal.class))).thenReturn("token-3");
        when(tokenProvider.expireSeconds()).thenReturn(7200L);

        LoginResultVO result = authService.login(new LoginRequest("dayixia@example.com", RAW_PASSWORD));

        assertThat(result.user().username()).isEqualTo("dayixia_001");
    }

    @Test
    void login_unknownAccount_sharesSameCodeAsWrongPassword() {
        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("bad"));

        assertThatThrownBy(() -> authService.login(new LoginRequest("nobody", RAW_PASSWORD)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.LOGIN_FAILED));
    }

    @Test
    void login_wrongPassword_sharesSameCodeAsUnknownAccount() {
        when(authenticationManager.authenticate(any()))
                .thenThrow(new UsernameNotFoundException("not found"));

        assertThatThrownBy(() -> authService.login(new LoginRequest("dayixia_001", "wrong1234")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.LOGIN_FAILED));
    }

    @Test
    void login_disabledAccount_mapsToAccountDisabled() {
        when(authenticationManager.authenticate(any())).thenThrow(new DisabledException("disabled"));

        assertThatThrownBy(() -> authService.login(new LoginRequest("dayixia_001", RAW_PASSWORD)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ACCOUNT_DISABLED));
    }

    @Test
    void logout_notLoggedIn_noRevocation() {
        authService.logout();

        verifyNoInteractions(tokenRevocationService);
    }

    @Test
    void logout_withTokenId_revokesCurrentTokenOnly() {
        when(currentUserContext.find()).thenReturn(Optional.of(new UserPrincipal(1L, "dayixia_001", Role.USER)));
        when(currentUserContext.currentTokenId()).thenReturn(Optional.of("jti-1"));

        authService.logout();

        verify(tokenRevocationService).revokeToken("jti-1");
        verify(tokenRevocationService, never()).revokeUser(any());
    }

    @Test
    void logout_legacyTokenWithoutId_revokesUserTokens() {
        when(currentUserContext.find()).thenReturn(Optional.of(new UserPrincipal(1L, "dayixia_001", Role.USER)));
        when(currentUserContext.currentTokenId()).thenReturn(Optional.empty());

        authService.logout();

        verify(tokenRevocationService).revokeUser(1L);
        verify(tokenRevocationService, never()).revokeToken(any());
    }

    private SysUser existingUser() {
        SysUser user = new SysUser();
        user.setId(1L);
        user.setUsername("dayixia_001");
        user.setEmail("dayixia@example.com");
        user.setPassword(ENCODED_PASSWORD);
        user.setNickname("");
        user.setAvatar("");
        user.setRole(Role.USER.code());
        user.setStatus(SysUser.STATUS_NORMAL);
        return user;
    }
}
