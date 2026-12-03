package com.dayixia.user.aop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;

import com.dayixia.common.BusinessException;
import com.dayixia.common.ErrorCode;
import com.dayixia.user.api.CurrentUserContext;
import com.dayixia.user.api.annotation.RequireLogin;
import com.dayixia.user.api.annotation.RequireRole;
import com.dayixia.user.api.enums.Role;
import com.dayixia.user.api.model.UserPrincipal;

/**
 * 方法级鉴权切面测试（对应测试计划 2.7）。
 */
@ExtendWith(MockitoExtension.class)
class UserAccessAspectTest {

    @Mock
    private CurrentUserContext currentUserContext;

    private SampleTarget proxy;

    @BeforeEach
    void setUp() {
        AspectJProxyFactory factory = new AspectJProxyFactory(new SampleTarget());
        factory.addAspect(new UserAccessAspect(currentUserContext));
        proxy = factory.getProxy();
    }

    @Test
    void requireLogin_loggedIn_passes() {
        when(currentUserContext.require()).thenReturn(new UserPrincipal(1L, "dayixia_001", Role.USER));

        assertThat(proxy.requireLogin()).isEqualTo("ok");
    }

    @Test
    void requireRole_admin_passes() {
        when(currentUserContext.require()).thenReturn(new UserPrincipal(1L, "admin01", Role.ADMIN));

        assertThat(proxy.requireAdmin()).isEqualTo("ok");
    }

    @Test
    void requireLogin_notLoggedIn_throws() {
        when(currentUserContext.require()).thenThrow(new BusinessException(ErrorCode.NOT_LOGGED_IN));

        assertThatThrownBy(() -> proxy.requireLogin())
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NOT_LOGGED_IN));
    }

    @Test
    void requireRole_roleMismatch_throws() {
        when(currentUserContext.require()).thenReturn(new UserPrincipal(1L, "dayixia_001", Role.USER));

        assertThatThrownBy(() -> proxy.requireAdmin())
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NO_PERMISSION));
    }

    @Test
    void unannotatedMethod_notIntercepted() {
        assertThat(proxy.plain()).isEqualTo("plain");
    }

    /**
     * 切面拦截样本（测试用桩，非生产代码）。
     */
    public static class SampleTarget {

        @RequireLogin
        public String requireLogin() {
            return "ok";
        }

        @RequireRole(Role.ADMIN)
        public String requireAdmin() {
            return "ok";
        }

        public String plain() {
            return "plain";
        }
    }
}
