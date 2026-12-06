package com.dayixia.ai.modelconfig.web;

import java.util.List;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.dayixia.ai.modelconfig.api.model.ChannelCreateRequest;
import com.dayixia.ai.modelconfig.api.model.ChannelStatusRequest;
import com.dayixia.ai.modelconfig.api.model.ChannelUpdateRequest;
import com.dayixia.ai.modelconfig.api.model.ChannelVO;
import com.dayixia.ai.modelconfig.impl.AiChannelService;
import com.dayixia.common.Result;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * 管理端接入通道接口。
 *
 * <p>统一挂在 /api/admin/ai/ 前缀下，管理员校验由过滤链的 /api/admin/** 规则完成，控制器不重复判定角色。
 */
@RestController
@RequestMapping("/api/admin/ai/channels")
@RequiredArgsConstructor
public class AdminAiChannelController {

    private final AiChannelService channelService;

    /**
     * 查询全部接入通道（含模型数量与脱敏密钥）。
     */
    @GetMapping
    public Result<List<ChannelVO>> list() {
        return Result.ok(channelService.listChannels());
    }

    /**
     * 新增接入通道。
     */
    @PostMapping
    public Result<ChannelVO> create(@Valid @RequestBody ChannelCreateRequest request) {
        return Result.ok(channelService.createChannel(request));
    }

    /**
     * 编辑接入通道；密钥留空表示不修改。
     */
    @PutMapping("/{id}")
    public Result<ChannelVO> update(@PathVariable("id") Long id,
                                    @Valid @RequestBody ChannelUpdateRequest request) {
        return Result.ok(channelService.updateChannel(id, request));
    }

    /**
     * 启用 / 停用通道。
     */
    @PutMapping("/{id}/status")
    public Result<Void> changeStatus(@PathVariable("id") Long id,
                                     @Valid @RequestBody ChannelStatusRequest request) {
        channelService.changeStatus(id, request.status());
        return Result.ok();
    }

    /**
     * 删除通道（通道下无模型时）。
     */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable("id") Long id) {
        channelService.deleteChannel(id);
        return Result.ok();
    }
}
