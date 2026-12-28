package com.dayixia.user.mapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.dayixia.user.api.enums.Role;
import com.dayixia.user.api.enums.UserStatus;
import com.dayixia.user.entity.SysUser;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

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
                        SysUser::getRejectReason, SysUser::getLastLoginTime, SysUser::getAuthVersion,
                        SysUser::getCreateTime);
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
     * 原子递增账号令牌版本，使该用户此前的访问令牌全部失效。
     *
     * <p>需要原子递增表达式无法由自动填充生成，因此按审计例外在语义方法中显式写入
     * {@code update_time} 与操作人 {@code update_user_id}；操作人无登录态时调用方传 0。
     *
     * @param userId     账号 ID
     * @param operatorId 操作人 ID，无登录态传 0
     * @param now        当前时间
     * @return 受影响行数
     */
    @Update("""
            UPDATE sys_user
            SET auth_version = auth_version + 1, update_time = #{now}, update_user_id = #{operatorId}
            WHERE id = #{userId} AND is_deleted = 0
            """)
    int incrementAuthVersion(@Param("userId") Long userId, @Param("operatorId") Long operatorId,
                             @Param("now") LocalDateTime now);

    /**
     * 按主键读取未删除账号当前令牌版本。
     *
     * @param userId 账号 ID
     * @return 当前令牌版本；账号不存在或已删除返回 null
     */
    default Long selectAuthVersionById(Long userId) {
        SysUser user = selectOne(new LambdaQueryWrapper<SysUser>()
                .select(SysUser::getAuthVersion)
                .eq(SysUser::getId, userId));
        return user == null ? null : user.getAuthVersion();
    }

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
     * @param id      用户 ID 精确筛选，可为空
     * @return 分页结果
     */
    default IPage<SysUser> selectPageUsers(IPage<SysUser> page, String keyword, UserStatus status, Long id) {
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
        if (id != null) {
            wrapper.eq(SysUser::getId, id);
        }
        return selectPage(page, wrapper);
    }

    /**
     * 查询全部正常状态管理员账号 ID，按 ID 升序。
     *
     * @return 管理员 ID 列表；无管理员返回空列表
     */
    default List<Long> selectNormalAdminIds() {
        return selectList(new LambdaQueryWrapper<SysUser>()
                .select(SysUser::getId)
                .eq(SysUser::getRole, Role.ADMIN)
                .eq(SysUser::getStatus, UserStatus.NORMAL)
                .orderByAsc(SysUser::getId))
                .stream()
                .map(SysUser::getId)
                .toList();
    }

    /**
     * 按当前状态条件更新账号状态。
     *
     * <p>使用实体加条件更新，由审计填充器写入 {@code update_time} 与 {@code update_user_id}，
     * 逻辑删除条件自动追加；{@code rejectReason} 为 null 时不更新该列，为空串时清空。
     *
     * @param userId       目标用户 ID
     * @param fromStatuses 允许流转的当前状态集合
     * @param targetStatus 目标状态
     * @param rejectReason 驳回原因；null 表示不改该列
     * @return 受影响行数；0 表示当前状态已变化或账号不存在
     */
    default int updateStatusByCondition(Long userId, Collection<UserStatus> fromStatuses,
                                        UserStatus targetStatus, String rejectReason) {
        SysUser patch = new SysUser();
        patch.setStatus(targetStatus);
        if (rejectReason != null) {
            patch.setRejectReason(rejectReason);
        }
        return update(patch, new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getId, userId)
                .in(SysUser::getStatus, fromStatuses));
    }
}
