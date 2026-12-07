package com.dayixia.user.converter;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.user.api.enums.Role;
import com.dayixia.user.api.model.AdminUserVO;
import com.dayixia.user.api.model.RegisterRequest;
import com.dayixia.user.api.model.UserProfileVO;
import com.dayixia.user.entity.SysUser;

/**
 * 对象转换测试（对应测试计划 2.9）：枚举按库值输出，不改变出参契约。
 */
class UserConverterTest {

    private final UserConverter converter = Mappers.getMapper(UserConverter.class);

    @Test
    void toProfile_mapsFieldsWithoutPassword() {
        SysUser user = existingUser();

        UserProfileVO profile = converter.toProfile(user);

        assertThat(profile.id()).isEqualTo(1L);
        assertThat(profile.username()).isEqualTo("dayixia_001");
        assertThat(profile.email()).isEqualTo("dayixia@example.com");
        assertThat(profile.nickname()).isEqualTo("小搭");
        assertThat(profile.avatar()).isEqualTo("/api/files/avatars/a.png");
        // 角色枚举输出库值，不是枚举名
        assertThat(profile.role()).isEqualTo("user");
    }

    @Test
    void toProfile_null_returnsNull() {
        assertThat(converter.toProfile(null)).isNull();
    }

    @Test
    void toAdminUser_formatsTimeAndCodes() {
        AdminUserVO vo = converter.toAdminUser(existingUser());

        assertThat(vo.lastLoginTime()).isEqualTo("2026-12-03 10:00:00");
        assertThat(vo.createTime()).isEqualTo("2026-12-03 09:00:00");
        assertThat(vo.role()).isEqualTo("user");
        assertThat(vo.status()).isEqualTo(1);
    }

    @Test
    void toAdminUser_nullEnums_returnNullCodes() {
        SysUser user = new SysUser();
        user.setId(1L);

        AdminUserVO vo = converter.toAdminUser(user);

        assertThat(vo.role()).isNull();
        assertThat(vo.status()).isNull();
    }

    @Test
    void toEntity_mapsAccountFieldsAndLeavesCredentialFieldsToService() {
        RegisterRequest request = new RegisterRequest("dayixia_001", "dayixia@example.com", "abc12345");

        SysUser user = converter.toEntity(request);

        assertThat(user.getUsername()).isEqualTo("dayixia_001");
        assertThat(user.getEmail()).isEqualTo("dayixia@example.com");
        assertThat(user.getPassword()).isNull();
        assertThat(user.getRole()).isNull();
        assertThat(user.getStatus()).isNull();
    }

    private SysUser existingUser() {
        SysUser user = new SysUser();
        user.setId(1L);
        user.setUsername("dayixia_001");
        user.setEmail("dayixia@example.com");
        user.setPassword("$2a$10$hash");
        user.setNickname("小搭");
        user.setAvatar("/api/files/avatars/a.png");
        user.setRole(Role.USER);
        user.setStatus(EnabledStatus.ENABLED);
        user.setLastLoginTime(LocalDateTime.of(2026, 12, 3, 10, 0, 0));
        user.setCreateTime(LocalDateTime.of(2026, 12, 3, 9, 0, 0));
        return user;
    }
}
