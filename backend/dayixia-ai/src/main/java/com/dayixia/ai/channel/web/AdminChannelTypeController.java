package com.dayixia.ai.channel.web;

import com.dayixia.ai.channel.api.model.ChannelTypeDescriptor;
import com.dayixia.ai.channel.support.ChannelTypeCatalog;
import com.dayixia.common.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 管理端渠道类型目录接口。
 *
 * <p>只返回类型描述符，供管理台渲染筛选器与表单；管理员校验由 /api/admin/** 规则完成。
 * 类型描述符本身就是 API 形状，直接返回，不再额外复制一层 VO。
 */
@RestController
@RequestMapping("/api/admin/ai/channel-types")
@RequiredArgsConstructor
public class AdminChannelTypeController {

    private final ChannelTypeCatalog typeCatalog;

    /**
     * 查询支持的渠道类型。
     */
    @GetMapping
    public Result<List<ChannelTypeDescriptor>> list() {
        return Result.ok(typeCatalog.list());
    }
}
