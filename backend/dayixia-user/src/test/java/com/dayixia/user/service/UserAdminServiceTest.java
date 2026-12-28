package com.dayixia.user.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.PageResult;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.user.api.enums.RevokeReason;
import com.dayixia.user.api.enums.Role;
import com.dayixia.user.api.enums.UserStatus;
import com.dayixia.user.api.event.UserApprovedEvent;
import com.dayixia.user.api.event.UserRejectedEvent;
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
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * 管理端用户列表与审核状态管理行为测试。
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
    @Mock
    private ApplicationEventPublisher eventPublisher;
    private UserAdminService userAdminService;

    @BeforeEach
    void setUp() {
        userAdminService = new UserAdminService(userMapper, userConverter, tokenRevocationService,
                refreshTokenService, eventPublisher);
    }

    @Test
    void pageUsers_returnsPageStructureIncludingRejectReason() {
        SysUser rejected = existingUser();
        rejected.setStatus(UserStatus.REJECTED);
        rejected.setRejectReason("资料不完整");
        Page<SysUser> page = new Page<>(1, 10);
        page.setRecords(List.of(rejected));
        page.setTotal(1);
        when(userMapper.selectPageUsers(any(), any(), any(), any())).thenReturn(page);

        PageResult<AdminUserVO> result = userAdminService.pageUsers(new UserPageQuery(1, 10, "dayixia", 3, null));

        assertThat(result.total()).isEqualTo(1);
        assertThat(result.page()).isEqualTo(1);
        assertThat(result.size()).isEqualTo(10);
        assertThat(result.list()).hasSize(1);
        assertThat(result.list().get(0).username()).isEqualTo("dayixia_001");
        assertThat(result.list().get(0).status()).isEqualTo(3);
        assertThat(result.list().get(0).rejectReason()).isEqualTo("资料不完整");
        assertThat(result.list().get(0).lastLoginTime()).isEqualTo("2026-12-03 10:00:00");
        assertThat(result.list().get(0).createTime()).isEqualTo("2026-12-03 09:00:00");
    }

    @Test
    void pageUsers_emptyResult() {
        when(userMapper.selectPageUsers(any(), any(), any(), any())).thenReturn(new Page<>(1, 10));

        PageResult<AdminUserVO> result = userAdminService.pageUsers(new UserPageQuery(1, 10, null, null, null));

        assertThat(result.total()).isZero();
        assertThat(result.list()).isEmpty();
    }

    @Test
    void pageUsers_normalizesOutOfRangePaging() {
        when(userMapper.selectPageUsers(any(), any(), any(), any())).thenReturn(new Page<>(1, 100));

        userAdminService.pageUsers(new UserPageQuery(0, 101, null, null, null));

        ArgumentCaptor<IPage<SysUser>> captor = ArgumentCaptor.forClass(IPage.class);
        verify(userMapper).selectPageUsers(captor.capture(), any(), any(), any());
        assertThat(captor.getValue().getCurrent()).isEqualTo(1);
        assertThat(captor.getValue().getSize()).isEqualTo(100);
    }

    @Test
    void pageUsers_nullPagingUsesDefaults() {
        when(userMapper.selectPageUsers(any(), any(), any(), any())).thenReturn(new Page<>(1, 10));

        userAdminService.pageUsers(new UserPageQuery(null, null, null, null, null));

        ArgumentCaptor<IPage<SysUser>> captor = ArgumentCaptor.forClass(IPage.class);
        verify(userMapper).selectPageUsers(captor.capture(), any(), any(), any());
        assertThat(captor.getValue().getCurrent()).isEqualTo(1);
        assertThat(captor.getValue().getSize()).isEqualTo(10);
    }

    @Test
    void pageUsers_statusAndIdFilter_passedToMapper() {
        when(userMapper.selectPageUsers(any(), any(), any(), any())).thenReturn(new Page<>(1, 10));

        userAdminService.pageUsers(new UserPageQuery(1, 10, null, UserStatus.PENDING.code(), 1002L));

        ArgumentCaptor<UserStatus> statusCaptor = ArgumentCaptor.forClass(UserStatus.class);
        ArgumentCaptor<Long> idCaptor = ArgumentCaptor.forClass(Long.class);
        verify(userMapper).selectPageUsers(any(), any(), statusCaptor.capture(), idCaptor.capture());
        assertThat(statusCaptor.getValue()).isEqualTo(UserStatus.PENDING);
        assertThat(idCaptor.getValue()).isEqualTo(1002L);
    }

    @Test
    void pageUsers_illegalStatus_rejected() {
        assertThatThrownBy(() -> userAdminService.pageUsers(new UserPageQuery(1, 10, null, 4, null)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        verifyNoInteractions(userMapper);
    }

    @Test
    void pageUsers_illegalId_rejected() {
        assertThatThrownBy(() -> userAdminService.pageUsers(new UserPageQuery(1, 10, null, null, 0L)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        verifyNoInteractions(userMapper);
    }

    @Test
    void updateUserStatus_disablesAccount() {
        SysUser target = existingUser();
        when(userMapper.selectProfileById(2L)).thenReturn(target);
        when(userMapper.updateStatusByCondition(eq(2L), anyCollection(), eq(UserStatus.DISABLED), eq(null)))
                .thenReturn(1);

        userAdminService.updateUserStatus(1L, 2L, EnabledStatus.DISABLED.code());

        verify(userMapper).updateStatusByCondition(2L,
                List.of(UserStatus.NORMAL, UserStatus.DISABLED), UserStatus.DISABLED, null);
        verify(tokenRevocationService).revokeUser(2L, 1L);
        verify(refreshTokenService).revokeAllByUser(2L, RevokeReason.DISABLED);
    }

    @Test
    void updateUserStatus_enableAccount_doesNotRevokeTokens() {
        SysUser target = existingUser();
        target.setStatus(UserStatus.DISABLED);
        when(userMapper.selectProfileById(2L)).thenReturn(target);
        when(userMapper.updateStatusByCondition(eq(2L), anyCollection(), eq(UserStatus.NORMAL), eq(null)))
                .thenReturn(1);

        userAdminService.updateUserStatus(1L, 2L, EnabledStatus.ENABLED.code());

        verify(userMapper).updateStatusByCondition(2L,
                List.of(UserStatus.NORMAL, UserStatus.DISABLED), UserStatus.NORMAL, null);
        verify(tokenRevocationService, never()).revokeUser(any(), any());
        verify(refreshTokenService, never()).revokeAllByUser(any(), any());
    }

    @Test
    void updateUserStatus_pendingAccount_rejected() {
        SysUser target = existingUser();
        target.setStatus(UserStatus.PENDING);
        when(userMapper.selectProfileById(2L)).thenReturn(target);

        assertThatThrownBy(() -> userAdminService.updateUserStatus(1L, 2L, EnabledStatus.DISABLED.code()))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.USER_STATUS_TRANSITION_INVALID));
        verify(userMapper, never()).updateStatusByCondition(any(), any(), any(), any());
    }

    @Test
    void updateUserStatus_selfOperation_rejected() {
        assertThatThrownBy(() -> userAdminService.updateUserStatus(1L, 1L, EnabledStatus.DISABLED.code()))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CANNOT_OPERATE_SELF));
    }

    @Test
    void updateUserStatus_targetMissing_throws() {
        when(userMapper.selectProfileById(99L)).thenReturn(null);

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

    @Test
    void approveUser_pendingAccount_updatesAndPublishesEvent() {
        SysUser target = existingUser();
        target.setStatus(UserStatus.PENDING);
        when(userMapper.selectProfileById(2L)).thenReturn(target);
        when(userMapper.updateStatusByCondition(eq(2L), anyCollection(), eq(UserStatus.NORMAL), eq("")))
                .thenReturn(1);

        userAdminService.approveUser(1L, 2L);

        ArgumentCaptor<Collection<UserStatus>> fromCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(userMapper).updateStatusByCondition(eq(2L), fromCaptor.capture(), eq(UserStatus.NORMAL), eq(""));
        assertThat(fromCaptor.getValue()).containsExactlyInAnyOrder(UserStatus.PENDING, UserStatus.REJECTED);
        verify(eventPublisher).publishEvent(new UserApprovedEvent(2L));
    }

    @Test
    void approveUser_rejectedAccount_canBeReapproved() {
        SysUser target = existingUser();
        target.setStatus(UserStatus.REJECTED);
        target.setRejectReason("旧原因");
        when(userMapper.selectProfileById(2L)).thenReturn(target);
        when(userMapper.updateStatusByCondition(eq(2L), anyCollection(), eq(UserStatus.NORMAL), eq("")))
                .thenReturn(1);

        userAdminService.approveUser(1L, 2L);

        verify(userMapper).updateStatusByCondition(eq(2L), anyCollection(), eq(UserStatus.NORMAL), eq(""));
    }

    @Test
    void approveUser_normalAccount_rejected() {
        when(userMapper.selectProfileById(2L)).thenReturn(existingUser());

        assertThatThrownBy(() -> userAdminService.approveUser(1L, 2L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.USER_STATUS_TRANSITION_INVALID));
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void approveUser_missingUser_throws() {
        when(userMapper.selectProfileById(2L)).thenReturn(null);

        assertThatThrownBy(() -> userAdminService.approveUser(1L, 2L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.USER_NOT_FOUND));
    }

    @Test
    void approveUser_concurrentStatusChange_throws() {
        SysUser target = existingUser();
        target.setStatus(UserStatus.PENDING);
        when(userMapper.selectProfileById(2L)).thenReturn(target);
        when(userMapper.updateStatusByCondition(eq(2L), anyCollection(), eq(UserStatus.NORMAL), eq("")))
                .thenReturn(0);

        assertThatThrownBy(() -> userAdminService.approveUser(1L, 2L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.USER_STATUS_TRANSITION_INVALID));
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void rejectUser_trimsReasonUpdatesAndPublishesEvent() {
        SysUser target = existingUser();
        target.setStatus(UserStatus.PENDING);
        when(userMapper.selectProfileById(2L)).thenReturn(target);
        when(userMapper.updateStatusByCondition(eq(2L), anyCollection(), eq(UserStatus.REJECTED), eq("资料不完整")))
                .thenReturn(1);

        userAdminService.rejectUser(1L, 2L, "  资料不完整  ");

        verify(userMapper).updateStatusByCondition(2L, List.of(UserStatus.PENDING),
                UserStatus.REJECTED, "资料不完整");
        verify(eventPublisher).publishEvent(new UserRejectedEvent(2L));
    }

    @Test
    void rejectUser_blankOrOversizedReason_rejected() {
        for (String reason : new String[]{null, "", "   ", "x".repeat(201)}) {
            assertThatThrownBy(() -> userAdminService.rejectUser(1L, 2L, reason))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        }
        verifyNoInteractions(userMapper);
    }

    @Test
    void rejectUser_nonPendingAccount_rejected() {
        SysUser target = existingUser();
        target.setStatus(UserStatus.REJECTED);
        when(userMapper.selectProfileById(2L)).thenReturn(target);

        assertThatThrownBy(() -> userAdminService.rejectUser(1L, 2L, "原因"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.USER_STATUS_TRANSITION_INVALID));
        verifyNoInteractions(eventPublisher);
    }

    private SysUser existingUser() {
        SysUser user = new SysUser();
        user.setId(1L);
        user.setUsername("dayixia_001");
        user.setEmail("dayixia@example.com");
        user.setNickname("小搭");
        user.setAvatarResourceId(0L);
        user.setRole(Role.USER);
        user.setStatus(UserStatus.NORMAL);
        user.setRejectReason("");
        user.setLastLoginTime(LocalDateTime.of(2026, 12, 3, 10, 0, 0));
        user.setCreateTime(LocalDateTime.of(2026, 12, 3, 9, 0, 0));
        return user;
    }
}
