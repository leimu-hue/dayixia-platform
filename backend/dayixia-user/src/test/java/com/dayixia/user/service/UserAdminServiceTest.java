package com.dayixia.user.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.PageResult;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.user.api.enums.RevokeReason;
import com.dayixia.user.api.enums.Role;
import com.dayixia.user.api.model.AdminUserVO;
import com.dayixia.user.api.model.UserPageQuery;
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

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 管理端用户列表与状态管理行为测试（对应测试计划 2.4）。
 */
@ExtendWith(MockitoExtension.class)
class UserAdminServiceTest {

    private final UserConverter userConverter = Mappers.getMapper(UserConverter.class);
    @Mock
    private UserMapper userMapper;
    @Mock
    private TokenRevocationService tokenRevocationService;
    @Mock
    private RefreshTokenService refreshTokenService;
    private UserAdminService userAdminService;

    @BeforeEach
    void setUp() {
        userAdminService = new UserAdminService(userMapper, userConverter, tokenRevocationService,
                refreshTokenService);
    }

    @Test
    void pageUsers_returnsPageStructure() {
        Page<SysUser> page = new Page<>(1, 10);
        page.setRecords(List.of(existingUser()));
        page.setTotal(1);
        when(userMapper.selectPageUsers(any(), any(), any())).thenReturn(page);

        PageResult<AdminUserVO> result = userAdminService.pageUsers(new UserPageQuery(1, 10, "dayixia", 1));

        assertThat(result.total()).isEqualTo(1);
        assertThat(result.page()).isEqualTo(1);
        assertThat(result.size()).isEqualTo(10);
        assertThat(result.list()).hasSize(1);
        assertThat(result.list().get(0).username()).isEqualTo("dayixia_001");
        assertThat(result.list().get(0).lastLoginTime()).isEqualTo("2026-12-03 10:00:00");
        assertThat(result.list().get(0).createTime()).isEqualTo("2026-12-03 09:00:00");
    }

    @Test
    void pageUsers_emptyResult() {
        when(userMapper.selectPageUsers(any(), any(), any())).thenReturn(new Page<>(1, 10));

        PageResult<AdminUserVO> result = userAdminService.pageUsers(new UserPageQuery(1, 10, null, null));

        assertThat(result.total()).isZero();
        assertThat(result.list()).isEmpty();
    }

    @Test
    void pageUsers_normalizesOutOfRangePaging() {
        when(userMapper.selectPageUsers(any(), any(), any())).thenReturn(new Page<>(1, 100));

        userAdminService.pageUsers(new UserPageQuery(0, 101, null, null));

        ArgumentCaptor<IPage<SysUser>> captor = ArgumentCaptor.forClass(IPage.class);
        verify(userMapper).selectPageUsers(captor.capture(), any(), any());
        assertThat(captor.getValue().getCurrent()).isEqualTo(1);
        assertThat(captor.getValue().getSize()).isEqualTo(100);
    }

    @Test
    void pageUsers_nullPagingUsesDefaults() {
        when(userMapper.selectPageUsers(any(), any(), any())).thenReturn(new Page<>(1, 10));

        userAdminService.pageUsers(new UserPageQuery(null, null, null, null));

        ArgumentCaptor<IPage<SysUser>> captor = ArgumentCaptor.forClass(IPage.class);
        verify(userMapper).selectPageUsers(captor.capture(), any(), any());
        assertThat(captor.getValue().getCurrent()).isEqualTo(1);
        assertThat(captor.getValue().getSize()).isEqualTo(10);
    }

    @Test
    void pageUsers_statusFilter_parsedToEnum() {
        when(userMapper.selectPageUsers(any(), any(), any())).thenReturn(new Page<>(1, 10));

        userAdminService.pageUsers(new UserPageQuery(1, 10, null, EnabledStatus.DISABLED.code()));

        ArgumentCaptor<EnabledStatus> captor = ArgumentCaptor.forClass(EnabledStatus.class);
        verify(userMapper).selectPageUsers(any(), any(), captor.capture());
        assertThat(captor.getValue()).isEqualTo(EnabledStatus.DISABLED);
    }

    @Test
    void pageUsers_illegalStatus_rejected() {
        assertThatThrownBy(() -> userAdminService.pageUsers(new UserPageQuery(1, 10, null, 2)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        verifyNoInteractions(userMapper);
    }

    @Test
    void updateUserStatus_disablesAccount() {
        when(userMapper.updateById(any(SysUser.class))).thenReturn(1);

        userAdminService.updateUserStatus(1L, 2L, EnabledStatus.DISABLED.code());

        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(userMapper).updateById(captor.capture());
        assertThat(captor.getValue().getId()).isEqualTo(2L);
        assertThat(captor.getValue().getStatus()).isEqualTo(EnabledStatus.DISABLED);
        // 禁用后该用户此前签发的全部凭证失效（访问令牌走撤销登记，刷新令牌按用户作废）
        verify(tokenRevocationService).revokeUser(2L, 1L);
        verify(refreshTokenService).revokeAllByUser(2L, RevokeReason.DISABLED);
    }

    @Test
    void updateUserStatus_enableAccount_doesNotRevokeTokens() {
        when(userMapper.updateById(any(SysUser.class))).thenReturn(1);

        userAdminService.updateUserStatus(1L, 2L, EnabledStatus.ENABLED.code());

        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(userMapper).updateById(captor.capture());
        assertThat(captor.getValue().getId()).isEqualTo(2L);
        assertThat(captor.getValue().getStatus()).isEqualTo(EnabledStatus.ENABLED);
        verify(tokenRevocationService, never()).revokeUser(any(), any());
        verify(refreshTokenService, never()).revokeAllByUser(any(), any());
    }

    @Test
    void updateUserStatus_selfOperation_rejected() {
        assertThatThrownBy(() -> userAdminService.updateUserStatus(1L, 1L, EnabledStatus.DISABLED.code()))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CANNOT_OPERATE_SELF));
    }

    @Test
    void updateUserStatus_targetMissing_throws() {
        when(userMapper.updateById(any(SysUser.class))).thenReturn(0);

        assertThatThrownBy(() -> userAdminService.updateUserStatus(1L, 99L, EnabledStatus.DISABLED.code()))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.USER_NOT_FOUND));
        verify(tokenRevocationService, never()).revokeUser(any(), any());
    }

    @Test
    void updateUserStatus_illegalStatus_throws() {
        assertThatThrownBy(() -> userAdminService.updateUserStatus(1L, 2L, 2))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
    }

    private SysUser existingUser() {
        SysUser user = new SysUser();
        user.setId(1L);
        user.setUsername("dayixia_001");
        user.setEmail("dayixia@example.com");
        user.setNickname("小搭");
        user.setAvatarResourceId(0L);
        user.setRole(Role.USER);
        user.setStatus(EnabledStatus.ENABLED);
        user.setLastLoginTime(LocalDateTime.of(2026, 12, 3, 10, 0, 0));
        user.setCreateTime(LocalDateTime.of(2026, 12, 3, 9, 0, 0));
        return user;
    }
}
