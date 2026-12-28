package com.dayixia.user.impl;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.user.api.CurrentUserContext;
import com.dayixia.user.api.enums.RevokeReason;
import com.dayixia.user.api.enums.Role;
import com.dayixia.user.api.enums.UserStatus;
import com.dayixia.user.api.event.UserRegisteredEvent;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * 注册、登录、续期与登出行为测试。
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    private static final String RAW_PASSWORD = "abc12345";
    private static final String ENCODED_PASSWORD = "$2a$10$encodedhash";
    private static final String CLIENT_IP = "127.0.0.1";
    private static final String USER_AGENT = "JUnit";
    private final UserConverter userConverter = Mappers.getMapper(UserConverter.class);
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
    @Mock
    private RefreshTokenService refreshTokenService;
    @Mock
    private LoginAttemptLimiter loginAttemptLimiter;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    private AuthServiceImpl authService;

    @BeforeEach
    void setUp() {
        authService = new AuthServiceImpl(authenticationManager, passwordEncoder, tokenProvider,
                currentUserContext, userMapper, userConverter, tokenRevocationService,
                refreshTokenService, loginAttemptLimiter, eventPublisher);
    }

    @Test
    void register_createsPendingAccountAndPublishesEvent() {
        RegisterRequest request = new RegisterRequest("dayixia_001", "dayixia@example.com", RAW_PASSWORD);
        when(passwordEncoder.encode(RAW_PASSWORD)).thenReturn(ENCODED_PASSWORD);
        when(userMapper.insert(any(SysUser.class))).thenAnswer(invocation -> {
            SysUser inserted = invocation.getArgument(0);
            inserted.setId(1L);
            return 1;
        });

        authService.register(request);

        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(userMapper).insert(captor.capture());
        SysUser inserted = captor.getValue();
        assertThat(inserted.getPassword()).isEqualTo(ENCODED_PASSWORD);
        assertThat(inserted.getPassword()).isNotEqualTo(RAW_PASSWORD);
        assertThat(inserted.getRole()).isEqualTo(Role.USER);
        assertThat(inserted.getStatus()).isEqualTo(UserStatus.PENDING);
        assertThat(inserted.getRejectReason()).isEmpty();
        assertThat(inserted.getLastLoginTime()).isNull();
        assertThat(inserted.getAuthVersion()).isZero();
        verify(refreshTokenService, never()).issue(any(), anyString(), anyString());
        verify(eventPublisher).publishEvent(new UserRegisteredEvent(1L, "dayixia_001", "dayixia@example.com"));
    }

    @Test
    void register_usernameConflict_mapsToUsernameExists() {
        RegisterRequest request = new RegisterRequest("dayixia_001", "dayixia@example.com", RAW_PASSWORD);
        when(userMapper.existsByUsername("dayixia_001")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.USERNAME_EXISTS));
        verify(userMapper, never()).insert(any(SysUser.class));
    }

    @Test
    void register_emailConflict_mapsToEmailExists() {
        RegisterRequest request = new RegisterRequest("dayixia_001", "dayixia@example.com", RAW_PASSWORD);
        when(userMapper.existsByEmail("dayixia@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.EMAIL_EXISTS));
        verify(userMapper, never()).insert(any(SysUser.class));
    }

    @Test
    void register_concurrentUniqueConflict_mapsToDataConflict() {
        RegisterRequest request = new RegisterRequest("dayixia_001", "dayixia@example.com", RAW_PASSWORD);
        when(passwordEncoder.encode(RAW_PASSWORD)).thenReturn(ENCODED_PASSWORD);
        when(userMapper.insert(any(SysUser.class)))
                .thenThrow(new DuplicateKeyException(
                        "Duplicate entry 'dayixia_001' for key 'sys_user.uk_sys_user_username'"));

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.DATA_CONFLICT));
    }

    @Test
    void login_issuesTokenPairAndClearsFailureCounter() {
        SysUser user = existingUser();
        when(userMapper.selectFullByAccount("dayixia_001")).thenReturn(user);
        when(userMapper.updateLastLogin(eq(1L), any(LocalDateTime.class))).thenReturn(1);
        when(tokenProvider.generate(any(UserPrincipal.class), anyLong())).thenReturn("access-2");
        when(refreshTokenService.issue(1L, CLIENT_IP, USER_AGENT)).thenReturn("refresh-2");

        LoginSession session = authService.login(new LoginRequest("dayixia_001", RAW_PASSWORD), CLIENT_IP, USER_AGENT);

        verify(loginAttemptLimiter).assertAllowed("dayixia_001", CLIENT_IP);
        verify(authenticationManager).authenticate(any(UsernamePasswordAuthenticationToken.class));
        assertThat(session.accessToken()).isEqualTo("access-2");
        assertThat(session.refreshToken()).isEqualTo("refresh-2");
        assertThat(session.user().id()).isEqualTo(1L);
        verify(loginAttemptLimiter).clear("dayixia_001", CLIENT_IP);
        verify(loginAttemptLimiter, never()).recordFailure(anyString(), anyString());

        ArgumentCaptor<LocalDateTime> loginTime = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(userMapper).updateLastLogin(eq(1L), loginTime.capture());
        verify(userMapper, never()).updateById(any(SysUser.class));
        assertThat(loginTime.getValue()).isBeforeOrEqualTo(LocalDateTime.now());
    }

    @Test
    void login_withEmail_succeeds() {
        when(userMapper.selectFullByAccount("dayixia@example.com")).thenReturn(existingUser());
        when(userMapper.updateLastLogin(eq(1L), any(LocalDateTime.class))).thenReturn(1);
        when(tokenProvider.generate(any(UserPrincipal.class), anyLong())).thenReturn("access-3");
        when(refreshTokenService.issue(1L, CLIENT_IP, USER_AGENT)).thenReturn("refresh-3");

        LoginSession session = authService.login(
                new LoginRequest("dayixia@example.com", RAW_PASSWORD), CLIENT_IP, USER_AGENT);

        assertThat(session.user().username()).isEqualTo("dayixia_001");
    }

    @Test
    void login_overThreshold_rejectedBeforeAuthentication() {
        doThrow(new BusinessException(ErrorCode.LOGIN_TOO_MANY_ATTEMPTS))
                .when(loginAttemptLimiter).assertAllowed("dayixia_001", CLIENT_IP);

        assertThatThrownBy(() -> authService.login(new LoginRequest("dayixia_001", RAW_PASSWORD), CLIENT_IP, USER_AGENT))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.LOGIN_TOO_MANY_ATTEMPTS));
        verifyNoInteractions(authenticationManager);
        verify(loginAttemptLimiter, never()).recordFailure(anyString(), anyString());
    }

    @Test
    void login_badCredentials_recordsFailure() {
        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("bad"));

        assertThatThrownBy(() -> authService.login(new LoginRequest("nobody", RAW_PASSWORD), CLIENT_IP, USER_AGENT))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.LOGIN_FAILED));
        verify(loginAttemptLimiter).recordFailure("nobody", CLIENT_IP);
        verify(loginAttemptLimiter, never()).clear(anyString(), anyString());
        verify(refreshTokenService, never()).issue(any(), anyString(), anyString());
    }

    @Test
    void login_unknownAccount_sharesSameCodeAsWrongPassword() {
        when(authenticationManager.authenticate(any()))
                .thenThrow(new UsernameNotFoundException("not found"));

        assertThatThrownBy(() -> authService.login(new LoginRequest("dayixia_001", "wrong1234"), CLIENT_IP, USER_AGENT))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.LOGIN_FAILED));
        verify(loginAttemptLimiter).recordFailure("dayixia_001", CLIENT_IP);
    }

    @Test
    void login_disabledAccount_notCounted() {
        SysUser user = existingUser();
        user.setStatus(UserStatus.DISABLED);
        when(userMapper.selectFullByAccount("dayixia_001")).thenReturn(user);

        assertThatThrownBy(() -> authService.login(new LoginRequest("dayixia_001", RAW_PASSWORD), CLIENT_IP, USER_AGENT))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ACCOUNT_DISABLED));
        verify(loginAttemptLimiter, never()).recordFailure(anyString(), anyString());
    }

    @Test
    void login_pendingAccount_rejectedWithoutCounting() {
        SysUser user = existingUser();
        user.setStatus(UserStatus.PENDING);
        when(userMapper.selectFullByAccount("dayixia_001")).thenReturn(user);

        assertThatThrownBy(() -> authService.login(new LoginRequest("dayixia_001", RAW_PASSWORD), CLIENT_IP, USER_AGENT))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ACCOUNT_PENDING_REVIEW));
        verify(loginAttemptLimiter, never()).recordFailure(anyString(), anyString());
    }

    @Test
    void login_rejectedAccount_returnsReasonWithoutCounting() {
        SysUser user = existingUser();
        user.setStatus(UserStatus.REJECTED);
        user.setRejectReason("资料不完整");
        when(userMapper.selectFullByAccount("dayixia_001")).thenReturn(user);

        assertThatThrownBy(() -> authService.login(new LoginRequest("dayixia_001", RAW_PASSWORD), CLIENT_IP, USER_AGENT))
                .isInstanceOfSatisfying(BusinessException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ACCOUNT_REJECTED);
                    assertThat(e.getArgs()).containsExactly("资料不完整");
                });
        verify(loginAttemptLimiter, never()).recordFailure(anyString(), anyString());
    }

    @Test
    void refresh_rotatesAndIssuesNewAccessToken() {
        UserPrincipal principal = new UserPrincipal(1L, "dayixia_001", Role.USER);
        when(refreshTokenService.rotate("old-refresh", CLIENT_IP, USER_AGENT))
                .thenReturn(new RotateResult(existingUser(), "new-refresh"));
        when(tokenProvider.generate(principal, 0L)).thenReturn("access-4");

        LoginSession session = authService.refresh("old-refresh", CLIENT_IP, USER_AGENT);

        assertThat(session.accessToken()).isEqualTo("access-4");
        assertThat(session.refreshToken()).isEqualTo("new-refresh");
        assertThat(session.user().username()).isEqualTo("dayixia_001");
    }

    @Test
    void refresh_invalidToken_propagatesError() {
        when(refreshTokenService.rotate(any(), anyString(), anyString()))
                .thenThrow(new BusinessException(ErrorCode.REFRESH_TOKEN_INVALID));

        assertThatThrownBy(() -> authService.refresh("bad", CLIENT_IP, USER_AGENT))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.REFRESH_TOKEN_INVALID));
        verify(tokenProvider, never()).generate(any(), anyLong());
    }

    @Test
    void logout_notLoggedIn_andNoRefreshToken_noSideEffect() {
        when(refreshTokenService.revokeByRawToken(null, RevokeReason.LOGOUT)).thenReturn(false);

        authService.logout(null);

        verifyNoInteractions(tokenRevocationService);
        verify(refreshTokenService, never()).revokeAllByUser(any(), any());
    }

    @Test
    void logout_withTokenId_revokesCurrentTokenAndFamily() {
        when(currentUserContext.find()).thenReturn(Optional.of(new UserPrincipal(1L, "dayixia_001", Role.USER)));
        when(currentUserContext.currentTokenId()).thenReturn(Optional.of("jti-1"));
        when(refreshTokenService.revokeByRawToken("refresh-1", RevokeReason.LOGOUT)).thenReturn(true);

        authService.logout("refresh-1");

        verify(tokenRevocationService).revokeToken("jti-1");
        verify(tokenRevocationService, never()).revokeUser(any(), any());
        verify(refreshTokenService).revokeByRawToken("refresh-1", RevokeReason.LOGOUT);
        verify(refreshTokenService, never()).revokeAllByUser(any(), any());
    }

    @Test
    void logout_authenticatedContextWithoutTokenId_failsWithoutUserWideFallback() {
        when(currentUserContext.find()).thenReturn(Optional.of(new UserPrincipal(1L, "dayixia_001", Role.USER)));
        when(currentUserContext.currentTokenId()).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.logout("refresh-1"))
                .isInstanceOf(IllegalStateException.class);

        verify(tokenRevocationService, never()).revokeUser(any(), any());
        verify(refreshTokenService, never()).revokeByRawToken(any(), any());
    }

    @Test
    void logout_refreshTokenNotResolved_fallsBackToUserRevocation() {
        when(currentUserContext.find()).thenReturn(Optional.of(new UserPrincipal(1L, "dayixia_001", Role.USER)));
        when(currentUserContext.currentTokenId()).thenReturn(Optional.of("jti-1"));
        when(refreshTokenService.revokeByRawToken("unknown", RevokeReason.LOGOUT)).thenReturn(false);

        authService.logout("unknown");

        verify(refreshTokenService).revokeAllByUser(1L, RevokeReason.LOGOUT);
    }

    private SysUser existingUser() {
        SysUser user = new SysUser();
        user.setId(1L);
        user.setUsername("dayixia_001");
        user.setEmail("dayixia@example.com");
        user.setPassword(ENCODED_PASSWORD);
        user.setNickname("");
        user.setAvatarResourceId(0L);
        user.setRole(Role.USER);
        user.setStatus(UserStatus.NORMAL);
        user.setRejectReason("");
        return user;
    }
}
