package com.dayixia.user.impl;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.dayixia.cache.CacheNames;
import com.dayixia.common.BusinessException;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.PageParams;
import com.dayixia.common.PageResult;
import com.dayixia.user.api.enums.RevokeReason;
import com.dayixia.user.api.model.AdminUserVO;
import com.dayixia.user.api.model.UserPageQuery;
import com.dayixia.user.converter.UserConverter;
import com.dayixia.user.entity.SysUser;
import com.dayixia.user.impl.security.token.RefreshTokenService;
import com.dayixia.user.impl.security.token.TokenRevocationService;
import com.dayixia.user.mapper.UserMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 管理端用户列表查询与账号状态管理（具体类，不建接口）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserAdminService {

    private final UserMapper userMapper;
    private final UserConverter userConverter;
    private final TokenRevocationService tokenRevocationService;
    private final RefreshTokenService refreshTokenService;

    /**
     * 分页查询用户列表（不含密码），按创建时间倒序。
     *
     * @param query 查询条件（分页口径见 {@link PageParams#normalize(Integer, Integer)}）
     * @return 分页结构
     * @throws BusinessException 状态筛选值非法
     */
    @Transactional(readOnly = true)
    public PageResult<AdminUserVO> pageUsers(UserPageQuery query) {
        PageParams params = PageParams.normalize(query.page(), query.size());
        EnabledStatus status = statusOf(query.status());
        IPage<SysUser> result = userMapper.selectPageUsers(new Page<>(params.page(), params.size()),
                query.keyword(), status);
        List<AdminUserVO> list = result.getRecords().stream().map(userConverter::toAdminUser).toList();
        return new PageResult<>(result.getTotal(), params.page(), params.size(), list);
    }

    /**
     * 启用 / 禁用账号。
     *
     * @param operatorId 操作人 ID（管理员）
     * @param userId     目标用户 ID
     * @param status     目标状态：0 禁用 / 1 正常
     * @throws BusinessException 状态值非法 / 不能操作自己 / 用户不存在
     */
    @CacheEvict(cacheNames = CacheNames.USER, key = "'user:' + #userId")
    @Transactional
    public void updateUserStatus(Long operatorId, Long userId, Integer status) {
        EnabledStatus target = statusOf(status);
        if (target == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "status");
        }
        if (operatorId.equals(userId)) {
            throw new BusinessException(ErrorCode.CANNOT_OPERATE_SELF);
        }
        SysUser patch = new SysUser();
        patch.setId(userId);
        patch.setStatus(target);
        if (userMapper.updateById(patch) == 0) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND, userId);
        }
        if (!target.isEnabled()) {
            // 禁用即失效该用户此前签发的全部凭证（访问令牌走撤销登记，刷新令牌按用户作废）；
            // 重新启用不登记，新签发凭证不受历史撤销影响
            tokenRevocationService.revokeUser(userId);
            refreshTokenService.revokeAllByUser(userId, RevokeReason.DISABLED);
        }
        log.info("User status updated operatorId={} userId={} status={}", operatorId, userId, target.code());
    }

    /**
     * 库值转状态枚举。
     *
     * @param status 库值（0 / 1），可为 null
     * @return 对应状态；入参为 null 返回 null
     * @throws BusinessException 取值不在枚举范围
     */
    private static EnabledStatus statusOf(Integer status) {
        if (status == null) {
            return null;
        }
        EnabledStatus parsed = EnabledStatus.ofCode(status);
        if (parsed == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "status");
        }
        return parsed;
    }
}
