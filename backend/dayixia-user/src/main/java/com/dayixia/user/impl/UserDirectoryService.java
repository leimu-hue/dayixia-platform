package com.dayixia.user.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.dayixia.user.api.UserDirectory;
import com.dayixia.user.entity.SysUser;
import com.dayixia.user.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 用户目录只读实现：按 ID 集合一次查询未删除用户的用户名。
 */
@Service
@RequiredArgsConstructor
public class UserDirectoryService implements UserDirectory {

    private final UserMapper userMapper;

    @Override
    @Transactional(readOnly = true)
    public Map<Long, String> findUsernames(Collection<Long> userIds) {
        Set<Long> distinctUserIds = Optional.ofNullable(userIds).orElse(new ArrayList<>())
                .stream().filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (distinctUserIds.isEmpty()) {
            return Map.of();
        }
        List<SysUser> users = userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                .select(SysUser::getId, SysUser::getUsername)
                .in(SysUser::getId, distinctUserIds));
        Map<Long, String> result = new LinkedHashMap<>();
        for (SysUser user : users) {
            result.put(user.getId(), user.getUsername());
        }
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> findNormalAdminIds() {
        List<Long> adminIds = userMapper.selectNormalAdminIds();
        return adminIds == null || adminIds.isEmpty() ? List.of() : adminIds;
    }
}
