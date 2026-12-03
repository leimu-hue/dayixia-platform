package com.dayixia.user.api;

import com.dayixia.user.api.model.LoginRequest;
import com.dayixia.user.api.model.LoginResultVO;
import com.dayixia.user.api.model.RegisterRequest;

/**
 * 认证能力契约（认证方式扩展点）。
 *
 * <p>业务方只依赖本契约与登录态模型；更换登录实现（如企业统一登录）时
 * 仅替换实现层，调用方不感知。契约内不得出现任何安全框架类型。
 */
public interface AuthService {

    /**
     * 注册账号并自动登录。
     *
     * @param request 注册请求（用户名 + 邮箱 + 密码）
     * @return 登录结果（凭证、有效期与用户资料）
     * @throws com.dayixia.common.BusinessException 用户名或邮箱已存在、参数不合法
     */
    LoginResultVO register(RegisterRequest request);

    /**
     * 以用户名或邮箱登录。
     *
     * @param request 登录请求（登录标识 + 密码）
     * @return 登录结果（凭证、有效期与用户资料）
     * @throws com.dayixia.common.BusinessException 账号或密码错误、账号已被禁用
     */
    LoginResultVO login(LoginRequest request);

    /**
     * 登出。令牌为无状态凭证，服务端不维护会话，客户端收到成功响应后丢弃凭证。
     */
    void logout();
}
