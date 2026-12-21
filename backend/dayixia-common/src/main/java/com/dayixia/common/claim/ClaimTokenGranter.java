package com.dayixia.common.claim;

import com.dayixia.common.enums.ClaimDomain;

/**
 * 持有者凭证统一授予契约。
 *
 * <p>会话抢占与各类后台任务只通过本接口按领域取得凭证、秒级授予时间与租约到期时间，
 * 不自行生成随机凭证或计算领域租约时长。
 */
public interface ClaimTokenGranter {

    /**
     * 按领域授予持有者凭证。
     *
     * @param domain 凭证使用领域
     * @return 统一授予结果，包含凭证、秒级授予时间与租约到期时间
     */
    ClaimGrant grant(ClaimDomain domain);
}
