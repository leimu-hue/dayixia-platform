package com.dayixia.server.project.web;

import com.dayixia.ai.channel.api.model.ChannelAccessIdentity;
import com.dayixia.ai.workspace.api.ProjectService;
import com.dayixia.ai.workspace.api.model.*;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.PageResult;
import com.dayixia.common.Result;
import com.dayixia.common.annotation.CurrentUser;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.user.api.model.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Set;

/**
 * 用户侧项目接口控制器：只做 HTTP 绑定与统一响应包装，并在组合根构造渠道身份。
 */
@RestController
@RequestMapping("/api/projects")
@RequiredArgsConstructor
public class ProjectController {

    private final ProjectService projectService;

    /**
     * 查询当前身份可用入口渠道。
     */
    @GetMapping("/channels")
    public Result<List<ProjectChannelOption>> channels(@CurrentUser UserPrincipal principal) {
        return Result.ok(projectService.listEntryChannels(identityOf(principal)));
    }

    /**
     * 分页查询当前用户的项目。
     */
    @GetMapping
    public Result<PageResult<ProjectSummary>> page(
            @CurrentUser UserPrincipal principal,
            @RequestParam(value = "page", required = false) Integer page,
            @RequestParam(value = "size", required = false) Integer size,
            @RequestParam(value = "keyword", required = false) String keyword) {
        return Result.ok(projectService.listOwned(principal.id(), new ProjectPageQuery(page, size, keyword)));
    }

    /**
     * 创建空白项目。
     */
    @PostMapping
    public Result<ProjectDetail> createBlank(@CurrentUser UserPrincipal principal,
                                             @RequestBody(required = false) ProjectCreateRequest request) {
        ProjectCreateCommand command = request == null
                ? new ProjectCreateCommand(null, null, null)
                : new ProjectCreateCommand(request.name(), request.description(), request.channelAccountId());
        return Result.ok(projectService.createBlank(principal.id(), identityOf(principal), command));
    }

    /**
     * 上传 zip 创建项目。
     */
    @PostMapping("/zip")
    public Result<ProjectDetail> createWithZip(
            @CurrentUser UserPrincipal principal,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "name", required = false) String name,
            @RequestParam(value = "description", required = false) String description,
            @RequestParam(value = "channelAccountId", required = false) Long channelAccountId) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "file");
        }
        try (InputStream input = file.getInputStream()) {
            return Result.ok(projectService.createWithZip(principal.id(), identityOf(principal),
                    new ProjectZipCommand(name, description, channelAccountId), input, file.getSize()));
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SYSTEM_BUSY, e);
        }
    }

    /**
     * 通过 GitHub 公开仓库链接创建项目。
     */
    @PostMapping("/github")
    public Result<ProjectDetail> createWithGithub(@CurrentUser UserPrincipal principal,
                                                  @RequestBody ProjectGithubRequest request) {
        ProjectGithubCommand command = request == null
                ? new ProjectGithubCommand(null, null, null, null)
                : new ProjectGithubCommand(request.url(), request.name(), request.description(),
                        request.channelAccountId());
        return Result.ok(projectService.createWithGithub(principal.id(), identityOf(principal), command));
    }

    /**
     * 查询项目详情。
     */
    @GetMapping("/{id}")
    public Result<ProjectDetail> detail(@CurrentUser UserPrincipal principal, @PathVariable("id") Long id) {
        return Result.ok(projectService.getOwned(principal.id(), id));
    }

    /**
     * 修改项目名称与描述。
     */
    @PutMapping("/{id}")
    public Result<ProjectDetail> update(@CurrentUser UserPrincipal principal,
                                        @PathVariable("id") Long id,
                                        @RequestBody(required = false) ProjectUpdateRequest request) {
        ProjectUpdateCommand command = request == null ? new ProjectUpdateCommand(null, null)
                : new ProjectUpdateCommand(request.name(), request.description());
        return Result.ok(projectService.rename(principal.id(), id, command));
    }

    /**
     * 逻辑删除项目。
     */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@CurrentUser UserPrincipal principal, @PathVariable("id") Long id) {
        projectService.delete(principal.id(), id);
        return Result.ok();
    }

    /**
     * 重试失败的初始内容导入。
     */
    @PostMapping("/{id}/init/retry")
    public Result<ProjectDetail> retryImport(@CurrentUser UserPrincipal principal, @PathVariable("id") Long id) {
        return Result.ok(projectService.retryImport(principal.id(), id));
    }

    private ChannelAccessIdentity identityOf(UserPrincipal principal) {
        return new ChannelAccessIdentity(principal.id(), Set.of(principal.role().code()));
    }
}
