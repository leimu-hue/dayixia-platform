package com.dayixia.ai.skill.web;

import com.dayixia.ai.skill.api.model.*;
import com.dayixia.ai.skill.domain.SkillSourceCommand;
import com.dayixia.ai.skill.impl.SkillVersionService;
import com.dayixia.ai.skill.service.SkillImportService;
import com.dayixia.ai.skill.service.SkillService;
import com.dayixia.ai.skill.staging.service.SkillBatchCommitService;
import com.dayixia.ai.skill.staging.service.SkillStagingService;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.PageResult;
import com.dayixia.common.Result;
import com.dayixia.common.annotation.CurrentUser;
import com.dayixia.common.exception.BusinessException;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * 管理端技能接口。
 *
 * <p>统一挂在 /api/admin/ai/skills 下，管理员校验由过滤链的 /api/admin/** 规则完成；
 * 控制器只做参数绑定与响应包装，业务规则全部在服务层。导入只保留「准备 → 勾选 → 提交」一条链路，
 * 重新同步保持单技能语义。
 */
@RestController
@RequestMapping("/api/admin/ai/skills")
@RequiredArgsConstructor
public class AdminSkillController {

    private final SkillService skillService;
    private final SkillVersionService versionService;
    private final SkillImportService importService;
    private final SkillStagingService stagingService;
    private final SkillBatchCommitService commitService;

    @PutMapping("/{id:[0-9]+}")
    public Result<Void> updateRemoved(@PathVariable("id") Long id) {
        throw new BusinessException(ErrorCode.API_NOT_FOUND);
    }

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
    @GetMapping("/{id:[0-9]+}")
    public Result<SkillDetailVO> detail(@PathVariable("id") Long id) {
        return Result.ok(skillService.detail(id));
    }

    /**
     * 上传技能包创建暂存批次，返回可勾选的候选技能。
     */
    @PostMapping("/imports/upload")
    public Result<SkillBatchVO> prepareUpload(@CurrentUser Long userId,
                                              @RequestPart("file") MultipartFile file) {
        SkillSourceCommand command = new SkillSourceCommand(file, null, null, null);
        return Result.ok(stagingService.prepare(command, userId));
    }

    /**
     * 从 GitHub / HTTPS 地址创建暂存批次。
     */
    @PostMapping("/imports/remote")
    public Result<SkillBatchVO> prepareRemote(@CurrentUser Long userId,
                                              @Valid @RequestBody SkillBatchRemoteRequest request) {
        SkillSourceCommand command = new SkillSourceCommand(null, request.url(), request.ref(), request.path());
        return Result.ok(stagingService.prepare(command, userId));
    }

    /**
     * 查询可继续的准备批次，供「继续上次准备」展示。
     */
    @GetMapping("/imports")
    public Result<SkillBatchListVO> resumableBatches(@CurrentUser Long userId) {
        return Result.ok(new SkillBatchListVO(stagingService.listResumable(userId)));
    }

    /**
     * 查询批次状态与候选清单。
     */
    @GetMapping("/imports/{batchId}")
    public Result<SkillBatchVO> batch(@CurrentUser Long userId,
                                      @PathVariable("batchId") String batchId,
                                      @RequestParam(defaultValue = "1") int candidatePage,
                                      @RequestParam(required = false) Integer candidateSize) {
        return Result.ok(stagingService.get(batchId, candidatePage, candidateSize, userId));
    }

    /**
     * 放弃未提交的暂存批次。
     */
    @DeleteMapping("/imports/{batchId}")
    public Result<Void> abandonBatch(@CurrentUser Long userId,
                                     @PathVariable("batchId") String batchId) {
        stagingService.abandon(batchId, userId);
        return Result.ok();
    }

    /**
     * 勾选多个技能一次写入平台。
     */
    @PostMapping("/imports/{batchId}/commit")
    public Result<SkillBatchCommitResultVO> commitBatch(@CurrentUser Long userId,
                                                        @PathVariable("batchId") String batchId,
                                                        @Valid @RequestBody SkillBatchCommitRequest request) {
        return Result.ok(commitService.commit(batchId, request, userId));
    }

    /**
     * 启用 / 停用技能。
     */
    @PutMapping("/{id:[0-9]+}/status")
    public Result<Void> changeStatus(@PathVariable("id") Long id,
                                     @Valid @RequestBody SkillStatusRequest request) {
        skillService.changeStatus(id, request.status());
        return Result.ok();
    }

    /**
     * 删除技能（逻辑删除，名称可重新导入）。
     */
    @DeleteMapping("/{id:[0-9]+}")
    public Result<Void> delete(@PathVariable("id") Long id) {
        skillService.delete(id);
        return Result.ok();
    }

    /**
     * 按原来源重新同步单个远程技能。
     */
    @PostMapping("/{id:[0-9]+}/resync")
    public Result<SkillResyncResultVO> resync(@PathVariable("id") Long id) {
        return Result.ok(importService.resync(id));
    }

    @GetMapping("/{id:[0-9]+}/versions")
    public Result<PageResult<SkillVersionVO>> versions(@PathVariable("id") Long id,
                                                       @RequestParam(required = false) String status,
                                                       @RequestParam(defaultValue = "1") Integer page,
                                                       @RequestParam(defaultValue = "10") Integer size) {
        return Result.ok(versionService.listVersions(id, status, page, size));
    }

    @GetMapping("/{id:[0-9]+}/versions/{versionId:[0-9]+}")
    public Result<SkillVersionDetailVO> versionDetail(@PathVariable("id") Long id,
                                                      @PathVariable("versionId") Long versionId) {
        return Result.ok(versionService.versionDetail(id, versionId));
    }

    @GetMapping("/{id:[0-9]+}/versions/{versionId:[0-9]+}/files/{*path}")
    public Result<SkillResourceVO> versionResource(@PathVariable("id") Long id,
                                                   @PathVariable("versionId") Long versionId,
                                                   @PathVariable("path") String path) {
        return Result.ok(versionService.readVersionResource(id, versionId, path));
    }

    @GetMapping("/{id:[0-9]+}/versions/{versionId:[0-9]+}/compare")
    public Result<SkillVersionCompareVO> compareVersion(@PathVariable("id") Long id,
                                                        @PathVariable("versionId") Long versionId,
                                                        @RequestParam(required = false) Long baseVersionId) {
        return Result.ok(versionService.compareVersion(id, versionId, baseVersionId));
    }

    @PostMapping("/{id:[0-9]+}/edit-version")
    public Result<SkillVersionDetailVO> ensureEditVersion(@PathVariable("id") Long id,
                                                          @RequestBody(required = false) SkillEditVersionEnsureRequest request) {
        return Result.ok(versionService.ensureEditVersion(id, request == null ? null : request.baseVersionId(),
                request != null && Boolean.TRUE.equals(request.overwrite())));
    }

    @PostMapping("/{id:[0-9]+}/edit-version/publish")
    public Result<SkillVersionVO> publishEditVersion(@CurrentUser Long userId,
                                                     @PathVariable("id") Long id,
                                                     @Valid @RequestBody(required = false) SkillVersionPublishRequest request) {
        return Result.ok(versionService.publishEditVersion(id, request == null ? null : request.note(), userId));
    }

    @DeleteMapping("/{id:[0-9]+}/edit-version")
    public Result<Void> discardEditVersion(@PathVariable("id") Long id) {
        versionService.discardEditVersion(id);
        return Result.ok();
    }

    /**
     * 预览技能文本资源。
     */
    @GetMapping("/{id:[0-9]+}/files/{*path}")
    public Result<SkillResourceVO> resource(@PathVariable("id") Long id, @PathVariable("path") String path) {
        return Result.ok(skillService.readResource(id, path));
    }
}
