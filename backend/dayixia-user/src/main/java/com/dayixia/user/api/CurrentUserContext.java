package com.dayixia.user.api;

import java.util.Optional;

import com.dayixia.user.api.model.UserPrincipal;

/**
 * 当前登录用户获取契约。
 *
 * <p>供鉴权切面、参数解析与业务层读取登录态；实现不得依赖具体登录实现细节。
 */
public interface CurrentUserContext {

    /**
     * 查询当前登录用户。
     *
     * @return 登录用户快照；未登录返回空
     */
    Optional<UserPrincipal> find();

    /**
     * 获取当前登录用户，未登录即失败。
     *
     * @return 登录用户快照
     * @throws com.dayixia.common.BusinessException 未登录
     */
    UserPrincipal require();
}
