package com.dayixia.user.api;

import java.util.Collection;
import java.util.Map;

/**
 * 用户目录只读契约：供管理端批量展示属主用户名。
 */
public interface UserDirectory {

    /**
     * 按用户 ID 批量查询用户名。
     *
     * @param userIds 用户 ID 集合
     * @return 用户 ID 到用户名的映射；不存在或已删除的用户不在结果中；空集合返回空映射
     */
    Map<Long, String> findUsernames(Collection<Long> userIds);
}
