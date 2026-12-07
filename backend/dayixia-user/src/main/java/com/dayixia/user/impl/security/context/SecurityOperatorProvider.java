package com.dayixia.user.impl.security.context;

import org.springframework.stereotype.Component;

import com.dayixia.common.OperatorProvider;
import com.dayixia.user.api.CurrentUserContext;
import com.dayixia.user.api.model.UserPrincipal;

import lombok.RequiredArgsConstructor;

/**
 * 操作人契约的安全框架适配实现（供审计字段填充使用）。
 *
 * <p>契约实现不得抛业务异常：无登录态返回 0（系统），保证填充链路不打断写库。
 */
@Component
@RequiredArgsConstructor
public class SecurityOperatorProvider implements OperatorProvider {

    private final CurrentUserContext currentUserContext;

    @Override
    public Long currentUserId() {
        return currentUserContext.find()
                .map(UserPrincipal::id)
                .orElse(0L);
    }
}
