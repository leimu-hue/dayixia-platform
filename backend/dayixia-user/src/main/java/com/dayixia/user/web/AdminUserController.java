package com.dayixia.user.web;

import com.dayixia.common.PageResult;
import com.dayixia.common.Result;
import com.dayixia.common.annotation.CurrentUser;
import com.dayixia.user.api.model.AdminUserVO;
import com.dayixia.user.api.model.UserPageQuery;
import com.dayixia.user.api.model.UserPrincipal;
import com.dayixia.user.api.model.UserRejectRequest;
import com.dayixia.user.api.model.UserStatusRequest;
import com.dayixia.user.service.UserAdminService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 管理端用户管理接口（仅管理员可用）。
 */
@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
public class AdminUserController {

    private final UserAdminService userAdminService;

    /**
     * 分页查询用户列表，支持按用户 ID、用户名或邮箱关键字与四态状态筛选。
     */
    @GetMapping
    public Result<PageResult<AdminUserVO>> pageUsers(@RequestParam(defaultValue = "1") int page,
                                                     @RequestParam(defaultValue = "10") int size,
                                                     @RequestParam(required = false) String keyword,
                                                     @RequestParam(required = false) Integer status,
                                                     @RequestParam(required = false) Long id) {
        return Result.ok(userAdminService.pageUsers(new UserPageQuery(page, size, keyword, status, id)));
    }

    /**
     * 启用 / 禁用账号。
     */
    @PutMapping("/{id}/status")
    public Result<Void> updateUserStatus(@CurrentUser UserPrincipal principal,
                                         @PathVariable("id") Long id,
                                         @Valid @RequestBody UserStatusRequest request) {
        userAdminService.updateUserStatus(principal.id(), id, request.status());
        return Result.ok();
    }

    /**
     * 审核通过账号。
     */
    @PostMapping("/{id}/approve")
    public Result<Void> approveUser(@CurrentUser UserPrincipal principal,
                                    @PathVariable("id") Long id) {
        userAdminService.approveUser(principal.id(), id);
        return Result.ok();
    }

    /**
     * 审核驳回账号。
     */
    @PostMapping("/{id}/reject")
    public Result<Void> rejectUser(@CurrentUser UserPrincipal principal,
                                   @PathVariable("id") Long id,
                                   @Valid @RequestBody UserRejectRequest request) {
        userAdminService.rejectUser(principal.id(), id, request.reason());
        return Result.ok();
    }
}
