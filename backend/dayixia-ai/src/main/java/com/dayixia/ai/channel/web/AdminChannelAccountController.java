package com.dayixia.ai.channel.web;

import com.dayixia.ai.channel.api.model.ChannelAccountBindingRequest;
import com.dayixia.ai.channel.api.model.ChannelAccountCreateRequest;
import com.dayixia.ai.channel.api.model.ChannelAccountPageQuery;
import com.dayixia.ai.channel.api.model.ChannelAccountStatusRequest;
import com.dayixia.ai.channel.api.model.ChannelAccountUpdateRequest;
import com.dayixia.ai.channel.api.model.ChannelAccountVO;
import com.dayixia.ai.channel.service.ChannelAccountService;
import com.dayixia.common.PageResult;
import com.dayixia.common.Result;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端渠道账号接口。
 *
 * <p>控制器只做参数绑定与响应包装；业务规则与事务边界在服务层。
 * 管理员校验由 /api/admin/** 规则完成，控制器不重复判定角色。
 */
@RestController
@RequestMapping("/api/admin/ai/channel-accounts")
@RequiredArgsConstructor
public class AdminChannelAccountController {

    private final ChannelAccountService accountService;

    /**
     * 分页查询渠道账号。
     */
    @GetMapping
    public Result<PageResult<ChannelAccountVO>> page(
            @RequestParam(value = "page", required = false) Integer page,
            @RequestParam(value = "size", required = false) Integer size,
            @RequestParam(value = "channelType", required = false) String channelType,
            @RequestParam(value = "status", required = false) Integer status,
            @RequestParam(value = "keyword", required = false) String keyword) {
        ChannelAccountPageQuery query = new ChannelAccountPageQuery(page, size, channelType, status, keyword);
        return Result.ok(accountService.page(query));
    }

    /**
     * 查询渠道账号详情。
     */
    @GetMapping("/{id}")
    public Result<ChannelAccountVO> detail(@PathVariable("id") Long id) {
        return Result.ok(accountService.detail(id));
    }

    /**
     * 新建渠道账号。
     */
    @PostMapping
    public Result<ChannelAccountVO> create(@Valid @RequestBody ChannelAccountCreateRequest request) {
        return Result.ok(accountService.create(request));
    }

    /**
     * 编辑渠道账号。
     */
    @PutMapping("/{id}")
    public Result<ChannelAccountVO> update(@PathVariable("id") Long id,
                                           @Valid @RequestBody ChannelAccountUpdateRequest request) {
        return Result.ok(accountService.update(id, request));
    }

    /**
     * 启用 / 停用渠道账号。
     */
    @PutMapping("/{id}/status")
    public Result<Void> changeStatus(@PathVariable("id") Long id,
                                     @Valid @RequestBody ChannelAccountStatusRequest request) {
        accountService.changeStatus(id, request.status());
        return Result.ok();
    }

    /**
     * 绑定 / 改绑 / 解绑智能体。
     */
    @PutMapping("/{id}/agent-binding")
    public Result<Void> setAgentBinding(@PathVariable("id") Long id,
                                        @Valid @RequestBody ChannelAccountBindingRequest request) {
        accountService.setAgentBinding(id, request);
        return Result.ok();
    }

    /**
     * 逻辑删除渠道账号。
     */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable("id") Long id) {
        accountService.delete(id);
        return Result.ok();
    }
}
