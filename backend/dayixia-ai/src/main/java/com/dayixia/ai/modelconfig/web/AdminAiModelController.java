package com.dayixia.ai.modelconfig.web;

import com.dayixia.ai.modelconfig.api.enums.Modality;
import com.dayixia.ai.modelconfig.api.model.*;
import com.dayixia.ai.modelconfig.service.AiModelService;
import com.dayixia.common.PageResult;
import com.dayixia.common.Result;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 管理端模型接口。
 *
 * <p>统一挂在 /api/admin/ai/ 前缀下，管理员校验由过滤链的 /api/admin/** 规则完成，控制器不重复判定角色。
 */
@RestController
@RequestMapping("/api/admin/ai/models")
@RequiredArgsConstructor
public class AdminAiModelController {

    private final AiModelService modelService;

    /**
     * 分页查询模型，支持通道、关键字、状态与输出模态筛选。
     */
    @GetMapping
    public Result<PageResult<ModelVO>> page(@RequestParam(defaultValue = "1") int page,
                                            @RequestParam(defaultValue = "10") int size,
                                            @RequestParam(required = false) Long channelId,
                                            @RequestParam(required = false) String keyword,
                                            @RequestParam(required = false) Integer status,
                                            @RequestParam(required = false) Modality outputModality) {
        return Result.ok(modelService.pageModels(new ModelPageQuery(channelId, page, size, keyword, status,
                outputModality)));
    }

    /**
     * 在指定通道下新增模型。
     */
    @PostMapping
    public Result<ModelVO> create(@Valid @RequestBody ModelCreateRequest request) {
        return Result.ok(modelService.createModel(request));
    }

    /**
     * 编辑模型；所属通道不可变更。
     */
    @PutMapping("/{id}")
    public Result<ModelVO> update(@PathVariable("id") Long id,
                                  @Valid @RequestBody ModelUpdateRequest request) {
        return Result.ok(modelService.updateModel(id, request));
    }

    /**
     * 启用 / 停用模型。
     */
    @PutMapping("/{id}/status")
    public Result<Void> changeStatus(@PathVariable("id") Long id,
                                     @Valid @RequestBody ModelStatusRequest request) {
        modelService.changeStatus(id, request.status());
        return Result.ok();
    }

    /**
     * 设为平台默认模型。
     */
    @PutMapping("/{id}/default")
    public Result<Void> setDefault(@PathVariable("id") Long id) {
        modelService.setDefault(id);
        return Result.ok();
    }

    /**
     * 删除模型。
     */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable("id") Long id) {
        modelService.deleteModel(id);
        return Result.ok();
    }

    /**
     * 发起连通性测试。
     */
    @PostMapping("/{id}/test")
    public Result<ModelTestResultVO> test(@PathVariable("id") Long id) {
        return Result.ok(modelService.testModel(id));
    }
}
