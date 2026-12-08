package com.dayixia.user.api;

import com.dayixia.user.api.model.UserPrincipal;

import java.util.Optional;

/**
 * 当前登录用户获取契约。
 *
 * <p>供登录态参数解析与业务层读取登录态；实现不得依赖具体登录实现细节。
 */
public interface CurrentUserContext {

    /**
     * 查询当前登录用户。
     *
     * @return 登录用户快照；未登录返回空
     */
    Optional<UserPrincipal> find();

    /**
     * 查询当前登录凭证的唯一标识（凭证级撤销用）。
     *
     * @return 凭证唯一标识；未登录或存量凭证无标识返回空
     */
    Optional<String> currentTokenId();

    /**
     * 获取当前登录用户，未登录即失败。
     *
     * @return 登录用户快照
     * @throws com.dayixia.common.exception.BusinessException 未登录
     */
    UserPrincipal require();
}
