package com.dayixia.user.impl.security.token;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.user.api.enums.AuthTokenStatus;
import com.dayixia.user.api.enums.RevokeReason;
import com.dayixia.user.api.enums.Role;
import com.dayixia.user.api.enums.UserStatus;
import com.dayixia.user.config.AuthProperties;
import com.dayixia.user.domain.RotateResult;
import com.dayixia.user.entity.SysAuthToken;
import com.dayixia.user.entity.SysUser;
import com.dayixia.user.mapper.SysAuthTokenMapper;
import com.dayixia.user.mapper.UserMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 刷新令牌签发、轮换与吊销测试（对应令牌治理 T2 / T7）。
 */
@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    private static final String SECRET = "test-secret-key-with-at-least-32-characters!!";
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 7, 12, 0, 0);
    private static final String RAW_TOKEN = "K7f2Q1mzRawTokenValue000000000000000000";

    @Mock
    private SysAuthTokenMapper authTokenMapper;
    @Mock
    private UserMapper userMapper;

    private RefreshTokenService refreshTokenService;

    private static SysAuthToken activeRecord() {
        SysAuthToken record = new SysAuthToken();
        record.setId(10L);
        record.setUserId(1L);
        record.setFamilyId("f1a2b3c4-0000-4000-8000-000000000001");
        record.setStatus(AuthTokenStatus.ACTIVE);
        record.setRevokeReason(RevokeReason.NONE);
        record.setExpireTime(NOW.plusDays(30));
        return record;
    }

    private static SysUser user() {
        SysUser user = new SysUser();
        user.setId(1L);
        user.setUsername("dayixia_001");
        user.setEmail("dayixia@example.com");
        user.setRole(Role.USER);
        user.setStatus(UserStatus.NORMAL);
        return user;
    }

    private void setUpService() {
        Clock clock = Clock.fixed(NOW.atZone(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault());
        refreshTokenService = new RefreshTokenService(authTokenMapper, userMapper,
                new AuthProperties(SECRET, 900L, 2_592_000L, 5, false), clock);
    }

    @Test
    void issue_persistsDigestInsteadOfPlaintext() {
        setUpService();

        String rawToken = refreshTokenService.issue(1L, "127.0.0.1", "JUnit");

        ArgumentCaptor<SysAuthToken> captor = ArgumentCaptor.forClass(SysAuthToken.class);
        verify(authTokenMapper).insert(captor.capture());
        SysAuthToken record = captor.getValue();
        assertThat(rawToken).hasSize(43);
        assertThat(record.getTokenHash()).hasSize(64).isEqualTo(RefreshTokenService.digest(rawToken));
        assertThat(record.getTokenHash()).isNotEqualTo(rawToken);
        assertThat(record.getFamilyId()).hasSize(36);
        assertThat(record.getStatus()).isEqualTo(AuthTokenStatus.ACTIVE);
        assertThat(record.getRevokeReason()).isEqualTo(RevokeReason.NONE);
        assertThat(record.getUserId()).isEqualTo(1L);
        assertThat(record.getCreateUserId()).isEqualTo(1L);
        assertThat(record.getUpdateUserId()).isEqualTo(1L);
        assertThat(record.getClientIp()).isEqualTo("127.0.0.1");
        assertThat(record.getUserAgent()).isEqualTo("JUnit");
        assertThat(record.getExpireTime()).isEqualTo(NOW.plusSeconds(2_592_000));
    }

    @Test
    void issue_eachCallStartsNewFamily() {
        setUpService();
        ArgumentCaptor<SysAuthToken> captor = ArgumentCaptor.forClass(SysAuthToken.class);

        refreshTokenService.issue(1L, "127.0.0.1", "JUnit");
        refreshTokenService.issue(1L, "127.0.0.1", "JUnit");

        verify(authTokenMapper, times(2)).insert(captor.capture());
        List<SysAuthToken> records = captor.getAllValues();
        assertThat(records.get(0).getFamilyId()).isNotEqualTo(records.get(1).getFamilyId());
    }

    @Test
    void issue_truncatesOversizedSourceFields() {
        setUpService();

        refreshTokenService.issue(1L, "1".repeat(60), "a".repeat(300));

        ArgumentCaptor<SysAuthToken> captor = ArgumentCaptor.forClass(SysAuthToken.class);
        verify(authTokenMapper).insert(captor.capture());
        assertThat(captor.getValue().getClientIp()).hasSize(45);
        assertThat(captor.getValue().getUserAgent()).hasSize(255);
    }

    @Test
    void issue_persistFailure_mapsToSystemBusy() {
        setUpService();
        when(authTokenMapper.insert(any(SysAuthToken.class))).thenThrow(new DataAccessResourceFailureException("down"));

        assertThatThrownBy(() -> refreshTokenService.issue(1L, "127.0.0.1", "JUnit"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SYSTEM_BUSY));
    }

    @Test
    void rotate_validToken_rotatesAndIssuesSameFamily() {
        setUpService();
        SysAuthToken record = activeRecord();
        when(authTokenMapper.selectByTokenHash(RefreshTokenService.digest(RAW_TOKEN))).thenReturn(record);
        when(authTokenMapper.revokeActive(10L, RevokeReason.ROTATE)).thenReturn(1);
        when(userMapper.selectProfileById(1L)).thenReturn(user());

        RotateResult result = refreshTokenService.rotate(RAW_TOKEN, "127.0.0.1", "JUnit");

        assertThat(result.user().getId()).isEqualTo(1L);
        assertThat(result.newRefreshToken()).isNotBlank().isNotEqualTo(RAW_TOKEN);
        ArgumentCaptor<SysAuthToken> captor = ArgumentCaptor.forClass(SysAuthToken.class);
        verify(authTokenMapper).insert(captor.capture());
        assertThat(captor.getValue().getFamilyId()).isEqualTo(record.getFamilyId());
        assertThat(captor.getValue().getStatus()).isEqualTo(AuthTokenStatus.ACTIVE);
    }

    @Test
    void rotate_unknownDigest_rejectedWithoutSideEffect() {
        setUpService();
        when(authTokenMapper.selectByTokenHash(anyString())).thenReturn(null);

        assertThatThrownBy(() -> refreshTokenService.rotate(RAW_TOKEN, "127.0.0.1", "JUnit"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.REFRESH_TOKEN_INVALID));
        verify(authTokenMapper, never()).insert(any(SysAuthToken.class));
        verify(authTokenMapper, never()).revokeActiveByFamily(anyString(), any());
    }

    @Test
    void rotate_blankToken_rejected() {
        setUpService();

        assertThatThrownBy(() -> refreshTokenService.rotate("  ", "127.0.0.1", "JUnit"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.REFRESH_TOKEN_INVALID));
        verifyNoInteractions(authTokenMapper);
    }

    @Test
    void rotate_expiredToken_markedExpiredThenRejected() {
        setUpService();
        SysAuthToken record = activeRecord();
        record.setExpireTime(NOW.minusMinutes(1));
        when(authTokenMapper.selectByTokenHash(RefreshTokenService.digest(RAW_TOKEN))).thenReturn(record);
        when(authTokenMapper.revokeActive(10L, RevokeReason.EXPIRED)).thenReturn(1);

        assertThatThrownBy(() -> refreshTokenService.rotate(RAW_TOKEN, "127.0.0.1", "JUnit"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.REFRESH_TOKEN_INVALID));
        // 先作废再拒绝，避免过期令牌被反复探测误判为重放
        verify(authTokenMapper).revokeActive(10L, RevokeReason.EXPIRED);
        verify(authTokenMapper, never()).revokeActiveByFamily(anyString(), any());
    }

    @Test
    void rotate_revokedToken_detectedAsReplayAndFamilyRevoked() {
        setUpService();
        SysAuthToken record = activeRecord();
        record.setStatus(AuthTokenStatus.REVOKED);
        when(authTokenMapper.selectByTokenHash(RefreshTokenService.digest(RAW_TOKEN))).thenReturn(record);
        when(authTokenMapper.revokeActiveByFamily(record.getFamilyId(), RevokeReason.REUSE)).thenReturn(1);

        assertThatThrownBy(() -> refreshTokenService.rotate(RAW_TOKEN, "127.0.0.1", "JUnit"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.REFRESH_TOKEN_INVALID));
        verify(authTokenMapper).revokeActiveByFamily(record.getFamilyId(), RevokeReason.REUSE);
        verify(authTokenMapper, never()).insert(any(SysAuthToken.class));
    }

    @Test
    void rotate_concurrentRotationLoses_familyRevoked() {
        setUpService();
        SysAuthToken record = activeRecord();
        when(authTokenMapper.selectByTokenHash(RefreshTokenService.digest(RAW_TOKEN))).thenReturn(record);
        when(authTokenMapper.revokeActive(10L, RevokeReason.ROTATE)).thenReturn(0);
        when(authTokenMapper.revokeActiveByFamily(record.getFamilyId(), RevokeReason.REUSE)).thenReturn(1);

        assertThatThrownBy(() -> refreshTokenService.rotate(RAW_TOKEN, "127.0.0.1", "JUnit"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.REFRESH_TOKEN_INVALID));
        verify(authTokenMapper).revokeActiveByFamily(record.getFamilyId(), RevokeReason.REUSE);
        verify(authTokenMapper, never()).insert(any(SysAuthToken.class));
    }

    @Test
    void rotate_userMissing_rejectedWithoutIssuing() {
        setUpService();
        when(authTokenMapper.selectByTokenHash(RefreshTokenService.digest(RAW_TOKEN))).thenReturn(activeRecord());
        when(authTokenMapper.revokeActive(10L, RevokeReason.ROTATE)).thenReturn(1);
        when(userMapper.selectProfileById(1L)).thenReturn(null);

        assertThatThrownBy(() -> refreshTokenService.rotate(RAW_TOKEN, "127.0.0.1", "JUnit"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.REFRESH_TOKEN_INVALID));
        verify(authTokenMapper, never()).insert(any(SysAuthToken.class));
    }

    @Test
    void rotate_disabledUser_rejectsAndRevokesFamily() {
        setUpService();
        SysAuthToken record = activeRecord();
        SysUser disabled = user();
        disabled.setStatus(UserStatus.DISABLED);
        when(authTokenMapper.selectByTokenHash(RefreshTokenService.digest(RAW_TOKEN))).thenReturn(record);
        when(authTokenMapper.revokeActive(10L, RevokeReason.ROTATE)).thenReturn(1);
        when(userMapper.selectProfileById(1L)).thenReturn(disabled);
        when(authTokenMapper.revokeActiveByFamily(record.getFamilyId(), RevokeReason.DISABLED)).thenReturn(1);

        assertThatThrownBy(() -> refreshTokenService.rotate(RAW_TOKEN, "127.0.0.1", "JUnit"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.REFRESH_TOKEN_INVALID));
        verify(authTokenMapper).revokeActiveByFamily(record.getFamilyId(), RevokeReason.DISABLED);
        verify(authTokenMapper, never()).insert(any(SysAuthToken.class));
    }

    @Test
    void rotate_pendingOrRejectedUser_rejectsAndRevokesFamily() {
        for (UserStatus status : new UserStatus[]{UserStatus.PENDING, UserStatus.REJECTED}) {
            setUpService();
            SysAuthToken record = activeRecord();
            SysUser blocked = user();
            blocked.setStatus(status);
            when(authTokenMapper.selectByTokenHash(RefreshTokenService.digest(RAW_TOKEN))).thenReturn(record);
            when(authTokenMapper.revokeActive(10L, RevokeReason.ROTATE)).thenReturn(1);
            when(userMapper.selectProfileById(1L)).thenReturn(blocked);

            assertThatThrownBy(() -> refreshTokenService.rotate(RAW_TOKEN, "127.0.0.1", "JUnit"))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.REFRESH_TOKEN_INVALID));
            verify(authTokenMapper, never()).insert(any(SysAuthToken.class));
        }
    }

    @Test
    void revokeByRawToken_hit_revokesWholeFamily() {
        setUpService();
        SysAuthToken record = activeRecord();
        when(authTokenMapper.selectByTokenHash(RefreshTokenService.digest(RAW_TOKEN))).thenReturn(record);
        when(authTokenMapper.revokeActiveByFamily(record.getFamilyId(), RevokeReason.LOGOUT)).thenReturn(1);

        boolean revoked = refreshTokenService.revokeByRawToken(RAW_TOKEN, RevokeReason.LOGOUT);

        assertThat(revoked).isTrue();
        verify(authTokenMapper).revokeActiveByFamily(record.getFamilyId(), RevokeReason.LOGOUT);
    }

    @Test
    void revokeByRawToken_miss_reportsNotFound() {
        setUpService();
        when(authTokenMapper.selectByTokenHash(anyString())).thenReturn(null);

        assertThat(refreshTokenService.revokeByRawToken(RAW_TOKEN, RevokeReason.LOGOUT)).isFalse();
    }

    @Test
    void revokeByRawToken_blank_skipsLookup() {
        setUpService();

        assertThat(refreshTokenService.revokeByRawToken(null, RevokeReason.LOGOUT)).isFalse();
        verifyNoInteractions(authTokenMapper);
    }

    @Test
    void revokeAllByUser_revokesActiveTokens() {
        setUpService();
        when(authTokenMapper.revokeActiveByUser(1L, RevokeReason.PASSWORD_CHANGED)).thenReturn(3);

        refreshTokenService.revokeAllByUser(1L, RevokeReason.PASSWORD_CHANGED);

        verify(authTokenMapper).revokeActiveByUser(1L, RevokeReason.PASSWORD_CHANGED);
    }

    @Test
    void revokeAllByUser_persistFailure_doesNotBreakCaller() {
        setUpService();
        when(authTokenMapper.revokeActiveByUser(anyLong(), any()))
                .thenThrow(new DataAccessResourceFailureException("down"));

        assertThatCode(() -> refreshTokenService.revokeAllByUser(1L, RevokeReason.DISABLED))
                .doesNotThrowAnyException();
    }

    @Test
    void revokeAllByUser_nullUser_skips() {
        setUpService();

        refreshTokenService.revokeAllByUser(null, RevokeReason.DISABLED);

        verify(authTokenMapper, never()).revokeActiveByUser(anyLong(), eq(RevokeReason.DISABLED));
    }
}
