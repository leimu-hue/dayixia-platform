package com.dayixia.user.web.support;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.annotation.CurrentUser;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.user.api.CurrentUserContext;
import com.dayixia.user.api.enums.Role;
import com.dayixia.user.api.model.UserPrincipal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.MethodParameter;

import java.lang.reflect.Method;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/**
 * {@link CurrentUser} 参数解析测试（对应测试计划 2.7 参数注入）。
 */
@ExtendWith(MockitoExtension.class)
class CurrentUserArgumentResolverTest {

    @Mock
    private CurrentUserContext currentUserContext;

    @Test
    void supportsParameter_onlyCurrentUserAnnotated() throws Exception {
        CurrentUserArgumentResolver resolver = new CurrentUserArgumentResolver(currentUserContext);

        assertThat(resolver.supportsParameter(parameter("handle", 0))).isTrue();
        assertThat(resolver.supportsParameter(parameter("plain", 0))).isFalse();
    }

    @Test
    void resolveArgument_requiredParameter_injectsPrincipal() throws Exception {
        UserPrincipal principal = new UserPrincipal(1L, "dayixia_001", Role.USER);
        when(currentUserContext.require()).thenReturn(principal);
        CurrentUserArgumentResolver resolver = new CurrentUserArgumentResolver(currentUserContext);

        Object resolved = resolver.resolveArgument(parameter("handle", 0), null, null, null);

        assertThat(resolved).isSameAs(principal);
    }

    @Test
    void resolveArgument_requiredParameter_notLoggedIn_throws() throws Exception {
        when(currentUserContext.require()).thenThrow(new BusinessException(ErrorCode.NOT_LOGGED_IN));
        CurrentUserArgumentResolver resolver = new CurrentUserArgumentResolver(currentUserContext);

        assertThatThrownBy(() -> resolver.resolveArgument(parameter("handle", 0), null, null, null))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NOT_LOGGED_IN));
    }

    @Test
    void resolveArgument_optionalParameter_returnsEmptyWhenNotLoggedIn() throws Exception {
        when(currentUserContext.find()).thenReturn(Optional.empty());
        CurrentUserArgumentResolver resolver = new CurrentUserArgumentResolver(currentUserContext);

        Object resolved = resolver.resolveArgument(parameter("handle", 1), null, null, null);

        assertThat(resolved).isEqualTo(Optional.empty());
    }

    @Test
    void resolveArgument_userIdParameter_injectsUserId() throws Exception {
        when(currentUserContext.require())
                .thenReturn(new UserPrincipal(9L, "dayixia_001", Role.USER));
        CurrentUserArgumentResolver resolver = new CurrentUserArgumentResolver(currentUserContext);

        Object resolved = resolver.resolveArgument(parameter("handleUserId"), null, null, null);

        assertThat(resolved).isEqualTo(9L);
    }

    private MethodParameter parameter(String methodName, int index) throws NoSuchMethodException {
        Method method = SampleHandler.class.getMethod(methodName, UserPrincipal.class, Optional.class);
        return new MethodParameter(method, index);
    }

    private MethodParameter parameter(String methodName) throws NoSuchMethodException {
        Method method = SampleHandler.class.getMethod(methodName, Long.class);
        return new MethodParameter(method, 0);
    }

    /**
     * 参数解析样本（测试用桩，非生产代码）。
     */
    public static class SampleHandler {

        public void handle(@CurrentUser UserPrincipal principal, @CurrentUser Optional<UserPrincipal> optional) {
        }

        public void handleUserId(@CurrentUser Long userId) {
        }

        public void plain(UserPrincipal principal, Optional<UserPrincipal> optional) {
        }
    }
}
