package com.dayixia.user.service;

import com.dayixia.cache.CacheNames;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.user.api.FileStorage;
import com.dayixia.user.api.enums.RevokeReason;
import com.dayixia.user.api.model.ChangePasswordRequest;
import com.dayixia.user.api.model.UpdateProfileRequest;
import com.dayixia.user.api.model.UserProfileVO;
import com.dayixia.user.converter.UserConverter;
import com.dayixia.user.entity.SysUser;
import com.dayixia.user.impl.security.token.RefreshTokenService;
import com.dayixia.user.impl.security.token.TokenRevocationService;
import com.dayixia.user.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 当前用户资料查询与维护、密码修改（具体类，不建接口）。
 *
 * <p>资料读查询走缓存；资料、密码变更立即失效对应缓存（事务提交后执行），
 * 取账号凭证的查询直连数据库不走缓存。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserProfileService {

    private final UserMapper userMapper;
    private final FileStorage fileStorage;
    private final UserConverter userConverter;
    private final PasswordEncoder passwordEncoder;
    private final TokenRevocationService tokenRevocationService;
    private final RefreshTokenService refreshTokenService;

    /**
     * 查询当前用户资料。
     *
     * @param userId 用户 ID
     * @return 资料对象（不含密码字段）
     * @throws BusinessException 用户不存在
     */
    @Cacheable(cacheNames = CacheNames.USER, key = "'user:' + #userId")
    @Transactional(readOnly = true)
    public UserProfileVO getProfile(Long userId) {
        return userConverter.toProfile(requireUser(userId));
    }

    /**
     * 修改昵称与头像。
     *
     * @param userId  用户 ID
     * @param request 资料修改请求
     * @return 更新后的资料对象
     * @throws BusinessException 用户不存在
     */
    @CacheEvict(cacheNames = CacheNames.USER, key = "'user:' + #userId")
    @Transactional
    public UserProfileVO updateProfile(Long userId, UpdateProfileRequest request) {
        SysUser user = requireUser(userId);
        Long oldAvatarResourceId = user.getAvatarResourceId();
        Long requestedAvatarResourceId = request.avatarResourceId();
        Long newAvatarResourceId = requestedAvatarResourceId == null
                ? oldAvatarResourceId : requestedAvatarResourceId;
        if (requestedAvatarResourceId != null && requestedAvatarResourceId > 0) {
            String contentType;
            try {
                contentType = fileStorage.contentType(requestedAvatarResourceId);
            } catch (BusinessException e) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, e, "avatarResourceId");
            }
            if (contentType == null || !contentType.startsWith("image/")) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "avatarResourceId");
            }
            boolean owned;
            try {
                owned = fileStorage.isAvatarOwnedBy(requestedAvatarResourceId, userId);
            } catch (BusinessException e) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, e, "avatarResourceId");
            }
            if (!owned) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "avatarResourceId");
            }
        }
        user.setNickname(request.nickname());
        user.setAvatarResourceId(newAvatarResourceId);
        if (userMapper.updateById(user) == 0) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND, userId);
        }
        if (oldAvatarResourceId != null && oldAvatarResourceId > 0
                && !oldAvatarResourceId.equals(newAvatarResourceId)) {
            fileStorage.requestDeleteAvatar(oldAvatarResourceId);
        }
        return userConverter.toProfile(user);
    }

    /**
     * 校验旧密码后修改密码。
     *
     * @param userId  用户 ID
     * @param request 密码修改请求（新密码格式由请求对象在边界处校验）
     * @throws BusinessException 用户不存在 / 原密码错误
     */
    @CacheEvict(cacheNames = CacheNames.USER, key = "'user:' + #userId")
    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest request) {
        // 取账号凭证直连数据库，不走缓存
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND, userId);
        }
        if (!passwordEncoder.matches(request.oldPassword(), user.getPassword())) {
            throw new BusinessException(ErrorCode.OLD_PASSWORD_WRONG);
        }
        SysUser patch = new SysUser();
        patch.setId(userId);
        patch.setPassword(passwordEncoder.encode(request.newPassword()));
        userMapper.updateById(patch);
        // 改密码即失效该用户此前签发的全部凭证，需重新登录
        tokenRevocationService.revokeUser(userId, userId);
        refreshTokenService.revokeAllByUser(userId, RevokeReason.PASSWORD_CHANGED);
        // 只记录变更事实，不记录任何密码内容
        log.info("Password changed userId={}", userId);
    }

    private SysUser requireUser(Long userId) {
        SysUser user = userMapper.selectProfileById(userId);
        if (user == null) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND, userId);
        }
        return user;
    }
}
