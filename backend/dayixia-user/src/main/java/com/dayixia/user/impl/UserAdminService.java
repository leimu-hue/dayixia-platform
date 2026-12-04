package com.dayixia.user.impl;

import java.util.List;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.dayixia.cache.CacheNames;
import com.dayixia.common.BusinessException;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.PageResult;
import com.dayixia.user.api.model.AdminUserVO;
import com.dayixia.user.api.model.UserPageQuery;
import com.dayixia.user.converter.UserConverter;
import com.dayixia.user.entity.SysUser;
import com.dayixia.user.impl.security.TokenRevocationService;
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

    private static final int DEFAULT_PAGE = 1;
    private static final int DEFAULT_SIZE = 10;
    private static final int MAX_SIZE = 100;

    private final UserMapper userMapper;
    private final UserConverter userConverter;
    private final TokenRevocationService tokenRevocationService;

    /**
     * 分页查询用户列表（不含密码），按创建时间倒序。
     *
     * @param query 查询条件（页码小于 1 取 1，页大小超过 100 截断为 100）
     * @return 分页结构
     */
    @Transactional(readOnly = true)
    public PageResult<AdminUserVO> pageUsers(UserPageQuery query) {
        int page = query.page() == null || query.page() < 1 ? DEFAULT_PAGE : query.page();
        int size = query.size() == null ? DEFAULT_SIZE : Math.min(Math.max(query.size(), 1), MAX_SIZE);
        IPage<SysUser> result = userMapper.selectPageUsers(new Page<>(page, size), query.keyword(), query.status());
        List<AdminUserVO> list = result.getRecords().stream().map(userConverter::toAdminUser).toList();
        return new PageResult<>(result.getTotal(), page, size, list);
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
        if (status == null || (status != SysUser.STATUS_DISABLED && status != SysUser.STATUS_NORMAL)) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "status");
        }
        if (operatorId.equals(userId)) {
            throw new BusinessException(ErrorCode.CANNOT_OPERATE_SELF);
        }
        SysUser patch = new SysUser();
        patch.setId(userId);
        patch.setStatus(status);
        if (userMapper.updateById(patch) == 0) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND, userId);
        }
        if (status == SysUser.STATUS_DISABLED) {
            // 禁用即失效该用户此前签发的全部凭证；重新启用不登记，新签发凭证不受历史撤销影响
            tokenRevocationService.revokeUser(userId);
        }
        log.info("User status updated operatorId={} userId={} status={}", operatorId, userId, status);
    }
}
