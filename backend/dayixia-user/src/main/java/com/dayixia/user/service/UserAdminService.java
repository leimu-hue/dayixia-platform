package com.dayixia.user.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.dayixia.cache.CacheNames;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.PageParams;
import com.dayixia.common.PageResult;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.user.api.enums.RevokeReason;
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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 管理端用户列表查询与账号审核、状态管理（具体类，不建接口）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserAdminService {

    private static final int MAX_REJECT_REASON_LENGTH = 200;

    private final UserMapper userMapper;
    private final UserConverter userConverter;
    private final TokenRevocationService tokenRevocationService;
    private final RefreshTokenService refreshTokenService;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * 分页查询用户列表（不含密码），按创建时间倒序。
     *
     * @param query 查询条件（分页口径见 {@link PageParams#normalize(Integer, Integer)}）
     * @return 分页结构
     * @throws BusinessException 状态筛选值非法或用户 ID 非正整数
     */
    @Transactional(readOnly = true)
    public PageResult<AdminUserVO> pageUsers(UserPageQuery query) {
        PageParams params = PageParams.normalize(query.page(), query.size());
        UserStatus status = UserStatus.ofCodeOrThrow(query.status(), "status");
        Long id = query.id();
        if (id != null && id <= 0) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "id");
        }
        IPage<SysUser> result = userMapper.selectPageUsers(new Page<>(params.page(), params.size()),
                query.keyword(), status, id);
        List<AdminUserVO> list = result.getRecords().stream().map(userConverter::toAdminUser).toList();
        return new PageResult<>(result.getTotal(), params.page(), params.size(), list);
    }

    /**
     * 启用 / 禁用账号：仅允许正常与禁用状态互转。
     *
     * @param operatorId 操作人 ID（管理员）
     * @param userId     目标用户 ID
     * @param status     目标状态：0 禁用 / 1 正常
     * @throws BusinessException 状态值非法 / 不能操作自己 / 用户不存在 / 状态流转非法
     */
    @CacheEvict(cacheNames = CacheNames.USER, key = "'user:' + #userId")
    @Transactional
    public void updateUserStatus(Long operatorId, Long userId, Integer status) {
        EnabledStatus target = EnabledStatus.ofCodeOrThrow(status, "status");
        if (target == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "status");
        }
        if (operatorId.equals(userId)) {
            throw new BusinessException(ErrorCode.CANNOT_OPERATE_SELF);
        }
        SysUser targetUser = userMapper.selectProfileById(userId);
        if (targetUser == null) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND, userId);
        }
        UserStatus current = targetUser.getStatus();
        if (current != UserStatus.NORMAL && current != UserStatus.DISABLED) {
            throw new BusinessException(ErrorCode.USER_STATUS_TRANSITION_INVALID);
        }
        UserStatus nextStatus = target.isEnabled() ? UserStatus.NORMAL : UserStatus.DISABLED;
        int affected = userMapper.updateStatusByCondition(userId,
                List.of(UserStatus.NORMAL, UserStatus.DISABLED), nextStatus, null);
        if (affected == 0) {
            throw new BusinessException(ErrorCode.USER_STATUS_TRANSITION_INVALID);
        }
        if (!target.isEnabled()) {
            // 禁用即失效该用户此前签发的全部凭证（访问令牌走版本递增，刷新令牌按用户作废）；
            // 重新启用不登记，新签发凭证不受历史撤销影响
            tokenRevocationService.revokeUser(userId, operatorId);
            refreshTokenService.revokeAllByUser(userId, RevokeReason.DISABLED);
        }
        log.info("User status updated operatorId={} userId={} status={}", operatorId, userId, target.code());
    }

    /**
     * 审核通过：待审核或已驳回账号转为正常并清空驳回原因。
     *
     * @param operatorId 操作人 ID（管理员）
     * @param userId     被审核用户 ID
     * @throws BusinessException 用户不存在 / 状态流转非法
     */
    @CacheEvict(cacheNames = CacheNames.USER, key = "'user:' + #userId")
    @Transactional
    public void approveUser(Long operatorId, Long userId) {
        SysUser target = userMapper.selectProfileById(userId);
        if (target == null) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND, userId);
        }
        UserStatus current = target.getStatus();
        if (current != UserStatus.PENDING && current != UserStatus.REJECTED) {
            throw new BusinessException(ErrorCode.USER_STATUS_TRANSITION_INVALID);
        }
        int affected = userMapper.updateStatusByCondition(userId,
                List.of(UserStatus.PENDING, UserStatus.REJECTED), UserStatus.NORMAL, "");
        if (affected == 0) {
            throw new BusinessException(ErrorCode.USER_STATUS_TRANSITION_INVALID);
        }
        eventPublisher.publishEvent(new UserApprovedEvent(userId));
        log.info("User approved operatorId={} userId={}", operatorId, userId);
    }

    /**
     * 审核驳回：待审核账号转为已驳回并记录驳回原因。
     *
     * @param operatorId 操作人 ID（管理员）
     * @param userId     被审核用户 ID
     * @param reason     驳回原因原文
     * @throws BusinessException 原因不合法 / 用户不存在 / 状态流转非法
     */
    @CacheEvict(cacheNames = CacheNames.USER, key = "'user:' + #userId")
    @Transactional
    public void rejectUser(Long operatorId, Long userId, String reason) {
        String trimmedReason = reason == null ? "" : reason.strip();
        if (trimmedReason.isEmpty() || trimmedReason.length() > MAX_REJECT_REASON_LENGTH) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "reason");
        }
        SysUser target = userMapper.selectProfileById(userId);
        if (target == null) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND, userId);
        }
        if (target.getStatus() != UserStatus.PENDING) {
            throw new BusinessException(ErrorCode.USER_STATUS_TRANSITION_INVALID);
        }
        int affected = userMapper.updateStatusByCondition(userId,
                List.of(UserStatus.PENDING), UserStatus.REJECTED, trimmedReason);
        if (affected == 0) {
            throw new BusinessException(ErrorCode.USER_STATUS_TRANSITION_INVALID);
        }
        eventPublisher.publishEvent(new UserRejectedEvent(userId));
        log.info("User rejected operatorId={} userId={}", operatorId, userId);
    }
}
