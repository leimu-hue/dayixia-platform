package com.dayixia.ai.agent.web;

import com.dayixia.ai.agent.api.model.AgentToolGroupVO;
import com.dayixia.ai.agent.converter.AgentToolConverter;
import com.dayixia.ai.tool.ToolRegistry;
import com.dayixia.common.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 管理端工具目录接口。
 *
 * <p>目录由启动期扫描 {@code @Tool} 生成，不读数据库；组内工具必须整组选择。
 */
@RestController
@RequestMapping("/api/admin/ai/tools")
@RequiredArgsConstructor
public class AdminAgentToolController {

    private final ToolRegistry toolRegistry;

    /**
     * 查询平台内置工具目录。
     */
    @GetMapping
    public Result<List<AgentToolGroupVO>> tools() {
        return Result.ok(AgentToolConverter.toVOList(toolRegistry.listGroups()));
    }
}
