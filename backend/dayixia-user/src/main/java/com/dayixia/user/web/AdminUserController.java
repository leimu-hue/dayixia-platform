package com.dayixia.user.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.dayixia.common.PageResult;
import com.dayixia.common.Result;
import com.dayixia.user.api.annotation.CurrentUser;
import com.dayixia.user.api.annotation.RequireRole;
import com.dayixia.user.api.model.AdminUserVO;
import com.dayixia.user.api.enums.Role;
import com.dayixia.user.api.model.UserPageQuery;
import com.dayixia.user.api.model.UserPrincipal;
import com.dayixia.user.api.model.UserStatusRequest;
import com.dayixia.user.impl.UserAdminService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * 管理端用户管理接口（仅管理员可用）。
 */
@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
public class AdminUserController {

    private final UserAdminService userAdminService;

    /**
     * 分页查询用户列表，支持用户名或邮箱关键字与状态筛选。
     */
    @GetMapping
    @RequireRole(Role.ADMIN)
    public Result<PageResult<AdminUserVO>> pageUsers(@RequestParam(defaultValue = "1") int page,
                                                    @RequestParam(defaultValue = "10") int size,
                                                    @RequestParam(required = false) String keyword,
                                                    @RequestParam(required = false) Integer status) {
        return Result.ok(userAdminService.pageUsers(new UserPageQuery(page, size, keyword, status)));
    }

    /**
     * 启用 / 禁用账号。
     */
    @PutMapping("/{id}/status")
    @RequireRole(Role.ADMIN)
    public Result<Void> updateUserStatus(@CurrentUser UserPrincipal principal,
                                         @PathVariable("id") Long id,
                                         @Valid @RequestBody UserStatusRequest request) {
        userAdminService.updateUserStatus(principal.id(), id, request.status());
        return Result.ok();
    }
}
