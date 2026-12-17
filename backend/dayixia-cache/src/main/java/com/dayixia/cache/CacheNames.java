package com.dayixia.cache;

/**
 * 缓存名与键规则常量统一定义，业务模块只引用不自造字符串。
 */
public final class CacheNames {

    /**
     * 用户资料读缓存，键规则 user:{userId}。
     */
    public static final String USER = "user";

    /**
     * 凭证级撤销黑名单，键为凭证唯一标识（jti）。
     */
    public static final String AUTH_TOKEN_REVOKED = "auth-token-revoked";

    /**
     * 用户级撤销时间戳，键为 userId。
     */
    public static final String USER_REVOKED_AT = "user-revoked-at";

    /**
     * 登录失败计数，键为「归一化账号 + 来源地址」。
     */
    public static final String AUTH_LOGIN_ATTEMPT = "auth-login-attempt";

    private CacheNames() {
    }

    /**
     * 技能编辑互斥锁键，格式为 lock:skill:{skillId}。
     */
    public static String skillLock(Long skillId) {
        return "lock:skill:" + skillId;
    }
}
