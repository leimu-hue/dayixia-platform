package com.dayixia.user.impl.security.context;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.dayixia.user.api.CurrentUserContext;
import com.dayixia.user.api.enums.Role;
import com.dayixia.user.api.model.UserPrincipal;

/**
 * 操作人契约适配测试（对应测试计划 2.6 无登录态兜底）。
 */
@ExtendWith(MockitoExtension.class)
class SecurityOperatorProviderTest {

    @Mock
    private CurrentUserContext currentUserContext;

    @Test
    void currentUserId_withLogin_returnsUserId() {
        when(currentUserContext.find()).thenReturn(Optional.of(new UserPrincipal(8L, "dayixia_001", Role.USER)));

        SecurityOperatorProvider provider = new SecurityOperatorProvider(currentUserContext);

        assertThat(provider.currentUserId()).isEqualTo(8L);
    }

    @Test
    void currentUserId_withoutLogin_returnsZero() {
        when(currentUserContext.find()).thenReturn(Optional.empty());

        SecurityOperatorProvider provider = new SecurityOperatorProvider(currentUserContext);

        assertThat(provider.currentUserId()).isZero();
    }
}
