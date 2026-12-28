package com.dayixia.user.service;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.user.api.FileStorage;
import com.dayixia.user.api.enums.RevokeReason;
import com.dayixia.user.api.enums.Role;
import com.dayixia.user.api.model.ChangePasswordRequest;
import com.dayixia.user.api.model.UpdateProfileRequest;
import com.dayixia.user.api.model.UserProfileVO;
import com.dayixia.user.converter.UserConverter;
import com.dayixia.user.entity.SysUser;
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
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 个人资料与密码修改行为测试（对应测试计划 2.3）。
 */
@ExtendWith(MockitoExtension.class)
class UserProfileServiceTest {

    private static final String OLD_PASSWORD = "abc12345";
    private static final String NEW_PASSWORD = "xyz67890";
    private static final String HASH = "$2a$10$hash";
    private final UserConverter userConverter = Mappers.getMapper(UserConverter.class);
    @Mock
    private UserMapper userMapper;
    @Mock
    private FileStorage fileStorage;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private TokenRevocationService tokenRevocationService;
    @Mock
    private RefreshTokenService refreshTokenService;
    private UserProfileService userProfileService;

    @BeforeEach
    void setUp() {
        userProfileService = new UserProfileService(userMapper, fileStorage, userConverter, passwordEncoder,
                tokenRevocationService, refreshTokenService);
    }

    @Test
    void getProfile_returnsProfileWithoutPassword() {
        when(userMapper.selectProfileById(1L)).thenReturn(existingUser());

        UserProfileVO profile = userProfileService.getProfile(1L);

        assertThat(profile.id()).isEqualTo(1L);
        assertThat(profile.username()).isEqualTo("dayixia_001");
        assertThat(profile.nickname()).isEqualTo("小搭");
    }

    @Test
    void getProfile_userNotFound_throws() {
        when(userMapper.selectProfileById(99L)).thenReturn(null);

        assertThatThrownBy(() -> userProfileService.getProfile(99L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.USER_NOT_FOUND));
    }

    @Test
    void updateProfile_updatesAndReturnsLatestProfile() {
        SysUser existing = existingUser();
        existing.setAvatarResourceId(11L);
        when(userMapper.selectProfileById(1L)).thenReturn(existing);
        when(fileStorage.contentType(22L)).thenReturn("image/png");
        when(fileStorage.isAvatarOwnedBy(22L, 1L)).thenReturn(true);
        when(userMapper.updateById(any(SysUser.class))).thenReturn(1);

        UserProfileVO profile = userProfileService.updateProfile(1L,
                new UpdateProfileRequest("新昵称", 22L));

        assertThat(profile.nickname()).isEqualTo("新昵称");
        assertThat(profile.avatar()).isEqualTo("/api/files/avatars/22");
        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(userMapper).updateById(captor.capture());
        assertThat(captor.getValue().getNickname()).isEqualTo("新昵称");
        assertThat(captor.getValue().getAvatarResourceId()).isEqualTo(22L);
        verify(fileStorage).requestDeleteAvatar(11L);
    }

    @Test
    void updateProfile_zeroAvatarResourceId_clearsAndSchedulesOldAvatar() {
        SysUser existing = existingUser();
        existing.setAvatarResourceId(11L);
        when(userMapper.selectProfileById(1L)).thenReturn(existing);
        when(userMapper.updateById(any(SysUser.class))).thenReturn(1);

        UserProfileVO profile = userProfileService.updateProfile(1L, new UpdateProfileRequest("小搭", 0L));

        assertThat(profile.avatar()).isEmpty();
        verify(fileStorage).requestDeleteAvatar(11L);
    }

    @Test
    void updateProfile_nullAvatarResourceId_doesNotModifyExistingAvatar() {
        SysUser existing = existingUser();
        existing.setAvatarResourceId(11L);
        when(userMapper.selectProfileById(1L)).thenReturn(existing);
        when(userMapper.updateById(any(SysUser.class))).thenReturn(1);

        UserProfileVO profile = userProfileService.updateProfile(1L, new UpdateProfileRequest("小搭", null));

        assertThat(profile.avatar()).isEqualTo("/api/files/avatars/11");
        verify(fileStorage, never()).requestDeleteAvatar(any());
        verify(fileStorage, never()).contentType(any());
    }

    @Test
    void updateProfile_nonImageResource_isRejectedBeforeUpdate() {
        when(userMapper.selectProfileById(1L)).thenReturn(existingUser());
        when(fileStorage.contentType(22L)).thenReturn("application/octet-stream");

        assertThatThrownBy(() -> userProfileService.updateProfile(1L, new UpdateProfileRequest("小搭", 22L)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        verify(userMapper, never()).updateById(any(SysUser.class));
    }

    @Test
    void updateProfile_avatarNotOwnedByCurrentUser_isRejectedBeforeUpdate() {
        when(userMapper.selectProfileById(1L)).thenReturn(existingUser());
        when(fileStorage.contentType(22L)).thenReturn("image/png");
        when(fileStorage.isAvatarOwnedBy(22L, 1L)).thenReturn(false);

        assertThatThrownBy(() -> userProfileService.updateProfile(1L, new UpdateProfileRequest("小搭", 22L)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        verify(userMapper, never()).updateById(any(SysUser.class));
        verify(fileStorage, never()).requestDeleteAvatar(any());
    }

    @Test
    void changePassword_wrongOldPassword_throws() {
        SysUser user = existingUser();
        user.setPassword(HASH);
        when(userMapper.selectById(1L)).thenReturn(user);
        when(passwordEncoder.matches("wrong1234", HASH)).thenReturn(false);

        assertThatThrownBy(() -> userProfileService.changePassword(1L,
                new ChangePasswordRequest("wrong1234", NEW_PASSWORD)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.OLD_PASSWORD_WRONG));
        verify(userMapper, never()).updateById(any(SysUser.class));
        verify(tokenRevocationService, never()).revokeUser(any(), any());
        verify(refreshTokenService, never()).revokeAllByUser(any(), any());
    }

    @Test
    void changePassword_encodesAndStoresNewPassword() {
        SysUser user = existingUser();
        user.setPassword(HASH);
        when(userMapper.selectById(1L)).thenReturn(user);
        when(passwordEncoder.matches(OLD_PASSWORD, HASH)).thenReturn(true);
        when(passwordEncoder.encode(NEW_PASSWORD)).thenReturn("$2a$10$newhash");
        when(userMapper.updateById(any(SysUser.class))).thenReturn(1);

        userProfileService.changePassword(1L, new ChangePasswordRequest(OLD_PASSWORD, NEW_PASSWORD));

        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(userMapper).updateById(captor.capture());
        assertThat(captor.getValue().getPassword()).isEqualTo("$2a$10$newhash");
        // 改密码后该用户此前签发的全部凭证失效（访问令牌走撤销登记，刷新令牌按用户作废）
        verify(tokenRevocationService).revokeUser(1L, 1L);
        verify(refreshTokenService).revokeAllByUser(1L, RevokeReason.PASSWORD_CHANGED);
    }

    @Test
    void changePassword_updateMiss_throwsWithoutRevokingTokens() {
        SysUser user = existingUser();
        user.setPassword(HASH);
        when(userMapper.selectById(1L)).thenReturn(user);
        when(passwordEncoder.matches(OLD_PASSWORD, HASH)).thenReturn(true);
        when(passwordEncoder.encode(NEW_PASSWORD)).thenReturn("$2a$10$newhash");
        when(userMapper.updateById(any(SysUser.class))).thenReturn(0);

        assertThatThrownBy(() -> userProfileService.changePassword(1L,
                new ChangePasswordRequest(OLD_PASSWORD, NEW_PASSWORD)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.USER_NOT_FOUND));
        verify(tokenRevocationService, never()).revokeUser(any(), any());
        verify(refreshTokenService, never()).revokeAllByUser(any(), any());
    }

    @Test
    void changePassword_invalidNewPassword_rejected() {
        assertThatThrownBy(() -> userProfileService.changePassword(1L,
                new ChangePasswordRequest(OLD_PASSWORD, "abcdefg")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        verify(userMapper, never()).selectById(any());
    }

    private SysUser existingUser() {
        SysUser user = new SysUser();
        user.setId(1L);
        user.setUsername("dayixia_001");
        user.setEmail("dayixia@example.com");
        user.setPassword(HASH);
        user.setNickname("小搭");
        user.setAvatarResourceId(0L);
        user.setRole(Role.USER);
        user.setStatus(com.dayixia.user.api.enums.UserStatus.NORMAL);
        return user;
    }
}
