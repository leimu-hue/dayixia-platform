package com.dayixia.ai.skill.importer;

import com.dayixia.ai.skill.config.SkillImportProperties;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 远程地址守卫测试：回环 / 内网段默认拦截，开发画像放行后主机允许列表仍然生效。
 */
class RemoteUrlGuardTest {

    private static final URI LOOPBACK_ZIP = URI.create("https://127.0.0.1/a.zip");

    private static SkillImportProperties properties(List<String> allowedHosts, boolean allowLocalAddress) {
        return new SkillImportProperties(null, null, null, null, null, null, null, null, null, allowedHosts,
                allowLocalAddress, null, null, null, null, null, null);
    }

    @Test
    void loopbackAddressRejectedByDefault() {
        RemoteUrlGuard guard = new RemoteUrlGuard(properties(List.of("127.0.0.1"), false));

        assertThatThrownBy(() -> guard.validate(LOOPBACK_ZIP))
                .isInstanceOf(BusinessException.class)
                .extracting(exception -> ((BusinessException) exception).getErrorCode())
                .isEqualTo(ErrorCode.SKILL_SOURCE_FORBIDDEN);
    }

    @Test
    void permitLoopbackAddressForDevProfile() {
        RemoteUrlGuard guard = new RemoteUrlGuard(properties(List.of("127.0.0.1"), true));

        assertThatCode(() -> guard.validate(LOOPBACK_ZIP)).doesNotThrowAnyException();
    }

    @Test
    void hostAllowlistRemainsEnforcedWhenLoopbackAllowed() {
        RemoteUrlGuard guard = new RemoteUrlGuard(properties(List.of("127.0.0.1"), true));

        assertThatThrownBy(() -> guard.validate(URI.create("https://evil.example.com/a.zip")))
                .isInstanceOf(BusinessException.class)
                .extracting(exception -> ((BusinessException) exception).getErrorCode())
                .isEqualTo(ErrorCode.SKILL_SOURCE_FORBIDDEN);
    }
}
