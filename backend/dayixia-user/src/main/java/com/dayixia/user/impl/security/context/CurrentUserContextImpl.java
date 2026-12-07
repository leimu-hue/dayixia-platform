package com.dayixia.user.impl.security.context;

import java.util.Optional;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import com.dayixia.common.BusinessException;
import com.dayixia.common.ErrorCode;
import com.dayixia.user.api.CurrentUserContext;
import com.dayixia.user.api.model.UserPrincipal;
import com.dayixia.user.impl.security.token.TokenDetail;

/**
 * 登录态契约的安全框架适配实现。
 *
 * <p>只读当前线程的安全上下文，不感知登录实现细节；换登录实现时仅替换本类。
 */
@Component
public class CurrentUserContextImpl implements CurrentUserContext {

    @Override
    public Optional<UserPrincipal> find() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof UserPrincipal principal)) {
            return Optional.empty();
        }
        return Optional.of(principal);
    }

    @Override
    public UserPrincipal require() {
        return find().orElseThrow(() -> new BusinessException(ErrorCode.NOT_LOGGED_IN));
    }

    @Override
    public Optional<String> currentTokenId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getDetails() instanceof TokenDetail detail)) {
            return Optional.empty();
        }
        return Optional.ofNullable(detail.tokenId());
    }
}
