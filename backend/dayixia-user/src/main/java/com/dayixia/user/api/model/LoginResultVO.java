package com.dayixia.user.api.model;

/**
 * 登录结果：登录凭证、有效期与用户资料。
 */
public record LoginResultVO(String accessToken, String tokenType, Long expiresIn, UserProfileVO user) {

    /** 令牌类型，固定 Bearer。 */
    public static final String TOKEN_TYPE = "Bearer";
}
