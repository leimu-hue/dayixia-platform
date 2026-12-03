package com.dayixia.user.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.dayixia.common.Result;
import com.dayixia.user.api.annotation.CurrentUser;
import com.dayixia.user.api.annotation.RequireLogin;
import com.dayixia.user.api.model.ChangePasswordRequest;
import com.dayixia.user.api.model.UpdateProfileRequest;
import com.dayixia.user.api.model.UserPrincipal;
import com.dayixia.user.api.model.UserProfileVO;
import com.dayixia.user.impl.UserProfileService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * 个人资料与密码接口。
 */
@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserController {

    private final UserProfileService userProfileService;

    /**
     * 查询当前登录用户信息。
     */
    @GetMapping("/me")
    @RequireLogin
    public Result<UserProfileVO> me(@CurrentUser UserPrincipal principal) {
        return Result.ok(userProfileService.getProfile(principal.id()));
    }

    /**
     * 修改昵称与头像。
     */
    @PutMapping("/me")
    @RequireLogin
    public Result<UserProfileVO> updateMe(@CurrentUser UserPrincipal principal,
                                          @Valid @RequestBody UpdateProfileRequest request) {
        return Result.ok(userProfileService.updateProfile(principal.id(), request));
    }

    /**
     * 修改密码（校验原密码后设置新密码）。
     */
    @PutMapping("/password")
    @RequireLogin
    public Result<Void> changePassword(@CurrentUser UserPrincipal principal,
                                       @Valid @RequestBody ChangePasswordRequest request) {
        userProfileService.changePassword(principal.id(), request);
        return Result.ok();
    }
}
