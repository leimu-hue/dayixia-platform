package com.dayixia.user.mapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.user.entity.SysUser;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

/**
 * 账号表数据访问。
 *
 * <p>查询一律条件构造器 + 绑定参数，显式指定返回列；列表与详情查询排除密码列，
 * 仅登录链路的凭证查询返回密码列。
 */
public interface UserMapper extends BaseMapper<SysUser> {

    private static LambdaQueryWrapper<SysUser> profileWrapper() {
        return new LambdaQueryWrapper<SysUser>()
                .select(SysUser::getId, SysUser::getUsername, SysUser::getEmail, SysUser::getNickname,
                        SysUser::getAvatarResourceId, SysUser::getRole, SysUser::getStatus,
                        SysUser::getLastLoginTime, SysUser::getCreateTime);
    }

    /**
     * 按用户名或邮箱点查账号（登录链路专用，含密码列）。
     *
     * @param account 登录标识：用户名或邮箱
     * @return 账号记录；不存在返回 null
     */
    default SysUser selectFullByAccount(String account) {
        return selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, account)
                .or()
                .eq(SysUser::getEmail, account));
    }

    /**
     * 用户名是否已被占用。
     *
     * @param username 用户名
     * @return 存在返回 true
     */
    default boolean existsByUsername(String username) {
        return exists(new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username));
    }

    /**
     * 邮箱是否已被占用。
     *
     * @param email 邮箱
     * @return 存在返回 true
     */
    default boolean existsByEmail(String email) {
        return exists(new LambdaQueryWrapper<SysUser>().eq(SysUser::getEmail, email));
    }

    /**
     * 记录登录成功后的最近登录时间。
     *
     * <p>登录接口尚未建立登录态，且审计操作人应记账号本人，因此刻意绕开自动填充，
     * 在同一语句中显式更新 {@code update_time} 与 {@code update_user_id}。
     *
     * @param userId 账号 ID
     * @param now    当前时间
     * @return 受影响行数
     */
    @Update("""
            UPDATE sys_user
            SET last_login_time = #{now}, update_time = #{now}, update_user_id = #{userId}
            WHERE id = #{userId} AND is_deleted = 0
            """)
    int updateLastLogin(@Param("userId") Long userId, @Param("now") LocalDateTime now);

    /**
     * 按 ID 查询资料（不含密码列）。
     *
     * @param id 用户 ID
     * @return 账号记录；不存在返回 null
     */
    default SysUser selectProfileById(Long id) {
        return selectOne(profileWrapper().eq(SysUser::getId, id));
    }

    /**
     * 管理端分页查询（不含密码列），按创建时间倒序。
     *
     * @param page    分页参数
     * @param keyword 用户名或邮箱关键字（前缀匹配），可为空
     * @param status  账号状态筛选，可为空
     * @return 分页结果
     */
    default IPage<SysUser> selectPageUsers(IPage<SysUser> page, String keyword, EnabledStatus status) {
        LambdaQueryWrapper<SysUser> wrapper = profileWrapper().orderByDesc(SysUser::getCreateTime);
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(condition -> condition
                    .likeRight(SysUser::getUsername, keyword)
                    .or()
                    .likeRight(SysUser::getEmail, keyword));
        }
        if (status != null) {
            wrapper.eq(SysUser::getStatus, status);
        }
        return selectPage(page, wrapper);
    }
}
