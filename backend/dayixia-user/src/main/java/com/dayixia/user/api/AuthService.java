package com.dayixia.user.api;

import com.dayixia.user.api.model.LoginRequest;
import com.dayixia.user.api.model.LoginSession;
import com.dayixia.user.api.model.RegisterRequest;

/**
 * 认证能力契约（认证方式扩展点）。
 *
 * <p>业务方只依赖本契约与登录态模型；更换登录实现（如企业统一登录）时
 * 仅替换实现层，调用方不感知。契约内不得出现任何安全框架类型。
 *
 * <p>所有出参都以{@link LoginSession}承载双令牌明文，供 Web 层写入 HttpOnly Cookie；
 * 令牌不得进入响应体。
 */
public interface AuthService {

    /**
     * 注册账号并自动登录。
     *
     * @param request   注册请求（用户名 + 邮箱 + 密码）
     * @param clientIp  客户端地址（记录到刷新令牌，供审计）
     * @param userAgent 客户端标识（记录到刷新令牌，供审计）
     * @return 登录会话（用户资料 + 双令牌）
     * @throws com.dayixia.common.exception.BusinessException 用户名或邮箱已存在、参数不合法
     */
    LoginSession register(RegisterRequest request, String clientIp, String userAgent);

    /**
     * 以用户名或邮箱登录。
     *
     * @param request   登录请求（登录标识 + 密码）
     * @param clientIp  客户端地址（同时作为登录失败限流键的一部分）
     * @param userAgent 客户端标识（记录到刷新令牌，供审计）
     * @return 登录会话（用户资料 + 双令牌）
     * @throws com.dayixia.common.exception.BusinessException 登录过于频繁、账号或密码错误、账号已被禁用
     */
    LoginSession login(LoginRequest request, String clientIp, String userAgent);

    /**
     * 访问令牌到期后静默续期：校验并轮换刷新令牌，签发新的令牌对。
     *
     * @param refreshToken 刷新令牌明文（来自 HttpOnly Cookie）
     * @param clientIp     客户端地址
     * @param userAgent    客户端标识
     * @return 登录会话（用户资料 + 双令牌）
     * @throws com.dayixia.common.exception.BusinessException 续期凭据无效（摘要不存在、已过期、已作废）
     */
    LoginSession refresh(String refreshToken, String clientIp, String userAgent);

    /**
     * 登出：撤销当前访问令牌与刷新令牌所属的整个令牌族。无凭证时幂等返回。
     *
     * @param refreshToken 刷新令牌明文（来自 HttpOnly Cookie），可为空
     */
    void logout(String refreshToken);
}
