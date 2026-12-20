package com.dayixia.ai.workspace.web;

import com.dayixia.ai.workspace.api.ProjectService;
import com.dayixia.ai.workspace.api.model.*;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.OperatorProvider;
import com.dayixia.common.PageResult;
import com.dayixia.common.Result;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;

/**
 * 用户侧项目接口控制器：只做 HTTP 绑定与统一响应包装。
 */
@RestController
@RequestMapping("/api/projects")
@RequiredArgsConstructor
public class ProjectController {

    private final ProjectService projectService;
    private final OperatorProvider operatorProvider;

    private Long currentUserId() {
        Long userId = operatorProvider.currentUserId();
        if (userId == null || userId <= 0) {
            throw new BusinessException(ErrorCode.NOT_LOGGED_IN);
        }
        return userId;
    }

    /**
     * 分页查询当前用户的项目。
     */
    @GetMapping
    public Result<PageResult<ProjectSummary>> page(
            @RequestParam(value = "page", required = false) Integer page,
            @RequestParam(value = "size", required = false) Integer size,
            @RequestParam(value = "keyword", required = false) String keyword) {
        return Result.ok(projectService.listOwned(currentUserId(), new ProjectPageQuery(page, size, keyword)));
    }

    /**
     * 创建空白项目。
     */
    @PostMapping
    public Result<ProjectDetail> createBlank(@RequestBody(required = false) ProjectCreateRequest request) {
        ProjectCreateCommand command = request == null ? new ProjectCreateCommand(null, null)
                : new ProjectCreateCommand(request.name(), request.description());
        return Result.ok(projectService.createBlank(currentUserId(), command));
    }

    /**
     * 上传 zip 创建项目。
     */
    @PostMapping("/zip")
    public Result<ProjectDetail> createWithZip(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "name", required = false) String name,
            @RequestParam(value = "description", required = false) String description) {
        Long userId = currentUserId();
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "file");
        }
        try (InputStream input = file.getInputStream()) {
            return Result.ok(projectService.createWithZip(userId, new ProjectZipCommand(name, description),
                    input, file.getSize()));
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SYSTEM_BUSY, e);
        }
    }

    /**
     * 通过 GitHub 公开仓库链接创建项目。
     */
    @PostMapping("/github")
    public Result<ProjectDetail> createWithGithub(@RequestBody ProjectGithubRequest request) {
        ProjectGithubCommand command = request == null ? new ProjectGithubCommand(null, null, null)
                : new ProjectGithubCommand(request.url(), request.name(), request.description());
        return Result.ok(projectService.createWithGithub(currentUserId(), command));
    }

    /**
     * 查询项目详情。
     */
    @GetMapping("/{id}")
    public Result<ProjectDetail> detail(@PathVariable("id") Long id) {
        return Result.ok(projectService.getOwned(currentUserId(), id));
    }

    /**
     * 修改项目名称与描述。
     */
    @PutMapping("/{id}")
    public Result<ProjectDetail> update(@PathVariable("id") Long id,
                                       @RequestBody(required = false) ProjectUpdateRequest request) {
        ProjectUpdateCommand command = request == null ? new ProjectUpdateCommand(null, null)
                : new ProjectUpdateCommand(request.name(), request.description());
        return Result.ok(projectService.rename(currentUserId(), id, command));
    }

    /**
     * 逻辑删除项目。
     */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable("id") Long id) {
        projectService.delete(currentUserId(), id);
        return Result.ok();
    }

    /**
     * 重试失败的初始内容导入。
     */
    @PostMapping("/{id}/init/retry")
    public Result<ProjectDetail> retryImport(@PathVariable("id") Long id) {
        return Result.ok(projectService.retryImport(currentUserId(), id));
    }
}
