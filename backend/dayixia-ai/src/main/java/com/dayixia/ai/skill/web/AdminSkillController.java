package com.dayixia.ai.skill.web;

import com.dayixia.ai.skill.api.model.*;
import com.dayixia.ai.skill.service.SkillImportService;
import com.dayixia.ai.skill.service.SkillService;
import com.dayixia.common.PageResult;
import com.dayixia.common.Result;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * 管理端技能接口。
 *
 * <p>统一挂在 /api/admin/ai/skills 下，管理员校验由过滤链的 /api/admin/** 规则完成；
 * 控制器只做参数绑定与响应包装，业务规则全部在服务层。
 */
@RestController
@RequestMapping("/api/admin/ai/skills")
@RequiredArgsConstructor
public class AdminSkillController {

    private final SkillService skillService;
    private final SkillImportService importService;

    /**
     * 分页查询技能，支持关键字、状态与来源筛选。
     */
    @GetMapping
    public Result<PageResult<SkillVO>> page(@RequestParam(defaultValue = "1") int page,
                                            @RequestParam(defaultValue = "10") int size,
                                            @RequestParam(required = false) String keyword,
                                            @RequestParam(required = false) Integer status,
                                            @RequestParam(required = false) String sourceType) {
        return Result.ok(skillService.page(new SkillPageQuery(page, size, keyword, status, sourceType)));
    }

    /**
     * 查询技能详情，含指令正文与资源清单。
     */
    @GetMapping("/{id}")
    public Result<SkillDetailVO> detail(@PathVariable("id") Long id) {
        return Result.ok(skillService.detail(id));
    }

    /**
     * 上传 ZIP / Markdown 导入技能。
     */
    @PostMapping("/import")
    public Result<SkillImportResultVO> importUpload(@RequestPart("file") MultipartFile file,
                                                    @RequestParam(required = false) String path,
                                                    @RequestParam(defaultValue = "false") boolean overwrite) {
        return Result.ok(importService.importUpload(file, path, overwrite));
    }

    /**
     * 从 GitHub / HTTPS 地址导入技能。
     */
    @PostMapping("/import/remote")
    public Result<SkillImportResultVO> importRemote(@Valid @RequestBody SkillRemoteImportRequest request) {
        return Result.ok(importService.importRemote(request));
    }

    /**
     * 编辑描述、使用提示与排序值。
     */
    @PutMapping("/{id}")
    public Result<SkillVO> update(@PathVariable("id") Long id,
                                  @Valid @RequestBody SkillUpdateRequest request) {
        return Result.ok(skillService.update(id, request));
    }

    /**
     * 启用 / 停用技能。
     */
    @PutMapping("/{id}/status")
    public Result<Void> changeStatus(@PathVariable("id") Long id,
                                     @Valid @RequestBody SkillStatusRequest request) {
        skillService.changeStatus(id, request.status());
        return Result.ok();
    }

    /**
     * 删除技能（逻辑删除，名称可重新导入）。
     */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable("id") Long id) {
        skillService.delete(id);
        return Result.ok();
    }

    /**
     * 按原来源重新同步远程技能。
     */
    @PostMapping("/{id}/resync")
    public Result<SkillImportResultVO> resync(@PathVariable("id") Long id) {
        return Result.ok(importService.resync(id));
    }

    /**
     * 预览技能文本资源。
     */
    @GetMapping("/{id}/files/{*path}")
    public Result<SkillResourceVO> resource(@PathVariable("id") Long id, @PathVariable("path") String path) {
        return Result.ok(skillService.readResource(id, path));
    }
}
