package com.dayixia.user.impl.security;

import org.jspecify.annotations.NonNull;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Component;

import com.dayixia.user.api.enums.Role;
import com.dayixia.user.entity.SysUser;
import com.dayixia.user.mapper.UserMapper;

import lombok.RequiredArgsConstructor;

/**
 * 账号加载适配（供认证管理器使用）。
 *
 * <p>登录标识为用户名或邮箱，统一识别；查询直连数据库，不走缓存，
 * 保证禁用状态校验即时生效。账号不存在按凭证错误统一提示，防账号枚举。
 */
@Component
@RequiredArgsConstructor
public class DomainUserDetailsService implements UserDetailsService {

    private static final int STATUS_NORMAL = 1;

    private final UserMapper userMapper;

    @Override
    public UserDetails loadUserByUsername(@NonNull String account) throws UsernameNotFoundException {
        SysUser user = userMapper.selectFullByAccount(account);
        if (user == null) {
            throw new UsernameNotFoundException("Account not found");
        }
        return User.withUsername(account)
                .password(user.getPassword())
                .authorities("ROLE_" + Role.ofCode(user.getRole()).code())
                .disabled(user.getStatus() == null || user.getStatus() != STATUS_NORMAL)
                .build();
    }
}
