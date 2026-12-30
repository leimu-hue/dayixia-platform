package com.dayixia.ai.agent.web;

import com.dayixia.ai.agent.api.model.*;
import com.dayixia.ai.agent.service.AgentService;
import com.dayixia.common.PageResult;
import com.dayixia.common.Result;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 管理端智能体接口。
 *
 * <p>控制器只做参数绑定与响应包装；业务规则与事务边界在服务层。
 * 管理员校验由 /api/admin/** 规则完成，控制器不重复判定角色。
 */
@RestController
@RequestMapping("/api/admin/ai/agents")
@RequiredArgsConstructor
public class AdminAgentController {

    private final AgentService agentService;

    /**
     * 分页查询智能体。
     */
    @GetMapping
    public Result<PageResult<AgentVO>> page(
            @RequestParam(value = "page", required = false) Integer page,
            @RequestParam(value = "size", required = false) Integer size,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "status", required = false) Integer status) {
        return Result.ok(agentService.page(new AgentPageQuery(page, size, keyword, status)));
    }

    /**
     * 查询智能体详情。
     */
    @GetMapping("/{id}")
    public Result<AgentDetailVO> detail(@PathVariable("id") Long id) {
        return Result.ok(agentService.detail(id));
    }

    /**
     * 新建智能体。
     */
    @PostMapping
    public Result<AgentDetailVO> create(@Valid @RequestBody AgentCreateRequest request) {
        return Result.ok(agentService.create(request));
    }

    /**
     * 保存基本信息。
     */
    @PutMapping("/{id}/basic")
    public Result<AgentDetailVO> updateBasic(@PathVariable("id") Long id,
                                             @Valid @RequestBody AgentBasicUpdateRequest request) {
        return Result.ok(agentService.updateBasic(id, request));
    }

    /**
     * 保存提示词、欢迎语与推荐问题。
     */
    @PutMapping("/{id}/prompt")
    public Result<AgentDetailVO> updatePrompt(@PathVariable("id") Long id,
                                              @Valid @RequestBody AgentPromptUpdateRequest request) {
        return Result.ok(agentService.updatePrompt(id, request));
    }

    /**
     * 保存模型集合与默认模型。
     */
    @PutMapping("/{id}/models")
    public Result<AgentDetailVO> updateModels(@PathVariable("id") Long id,
                                              @Valid @RequestBody AgentModelsUpdateRequest request) {
        return Result.ok(agentService.updateModels(id, request));
    }

    /**
     * 保存智能体上下文压缩配置。
     */
    @PutMapping("/{id}/compaction")
    public Result<AgentDetailVO> updateCompaction(@PathVariable("id") Long id,
                                                  @Valid @RequestBody AgentCompactionUpdateRequest request) {
        return Result.ok(agentService.updateCompaction(id, request));
    }

    /**
     * 保存技能与工具挂载。
     */
    @PutMapping("/{id}/capabilities")
    public Result<AgentDetailVO> updateCapabilities(@PathVariable("id") Long id,
                                                    @Valid @RequestBody AgentCapabilitiesUpdateRequest request) {
        return Result.ok(agentService.updateCapabilities(id, request));
    }

    /**
     * 启用 / 停用智能体。
     */
    @PutMapping("/{id}/status")
    public Result<Void> changeStatus(@PathVariable("id") Long id,
                                     @Valid @RequestBody AgentStatusRequest request) {
        agentService.changeStatus(id, request.status());
        return Result.ok();
    }

    /**
     * 逻辑删除智能体。
     */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable("id") Long id) {
        agentService.delete(id);
        return Result.ok();
    }
}
