package com.dayixia.user.mapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dayixia.user.api.enums.AuthTokenStatus;
import com.dayixia.user.api.enums.RevokeReason;
import com.dayixia.user.entity.SysAuthToken;

/**
 * 登录刷新令牌表数据访问。
 *
 * <p>一切写操作都以条件更新表达：作废仅对「有效」行生效，影响行数即并发结果，
 * 用于保证同一族同一时刻至多一行有效。
 */
public interface SysAuthTokenMapper extends BaseMapper<SysAuthToken> {

    private static SysAuthToken revokePatch(RevokeReason reason) {
        SysAuthToken patch = new SysAuthToken();
        patch.setStatus(AuthTokenStatus.REVOKED);
        patch.setRevokeReason(reason);
        return patch;
    }

    /**
     * 按摘要点查令牌记录。
     *
     * @param tokenHash 令牌 SHA-256 摘要
     * @return 令牌记录；不存在返回 null
     */
    default SysAuthToken selectByTokenHash(String tokenHash) {
        return selectOne(new LambdaQueryWrapper<SysAuthToken>()
                .eq(SysAuthToken::getTokenHash, tokenHash));
    }

    /**
     * 条件作废单个有效令牌。
     *
     * @param id     记录 ID
     * @param reason 作废原因
     * @return 影响行数；0 表示该行已不是有效状态（并发落败或已作废）
     */
    default int revokeActive(Long id, RevokeReason reason) {
        return update(revokePatch(reason), new LambdaUpdateWrapper<SysAuthToken>()
                .eq(SysAuthToken::getId, id)
                .eq(SysAuthToken::getStatus, AuthTokenStatus.ACTIVE));
    }

    /**
     * 按族批量作废有效令牌。
     *
     * @param familyId 族标识
     * @param reason   作废原因
     * @return 影响行数
     */
    default int revokeActiveByFamily(String familyId, RevokeReason reason) {
        return update(revokePatch(reason), new LambdaUpdateWrapper<SysAuthToken>()
                .eq(SysAuthToken::getFamilyId, familyId)
                .eq(SysAuthToken::getStatus, AuthTokenStatus.ACTIVE));
    }

    /**
     * 按用户批量作废有效令牌。
     *
     * @param userId 用户 ID
     * @param reason 作废原因
     * @return 影响行数
     */
    default int revokeActiveByUser(Long userId, RevokeReason reason) {
        return update(revokePatch(reason), new LambdaUpdateWrapper<SysAuthToken>()
                .eq(SysAuthToken::getUserId, userId)
                .eq(SysAuthToken::getStatus, AuthTokenStatus.ACTIVE));
    }
}
