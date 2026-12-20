package com.dayixia.server.admin.web;

import com.dayixia.ai.workspace.api.ProjectService;
import com.dayixia.ai.workspace.api.model.*;
import com.dayixia.common.PageResult;
import com.dayixia.server.admin.model.AdminProjectDetailVO;
import com.dayixia.server.admin.model.AdminProjectVO;
import com.dayixia.server.admin.model.OwnerVO;
import com.dayixia.common.Result;
import com.dayixia.user.api.UserDirectory;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 管理端项目只读接口：只组合 workspace.api 与 user.api，不提供消息与文件能力。
 */
@RestController
@RequestMapping("/api/admin/projects")
@RequiredArgsConstructor
public class AdminProjectController {

    private final ProjectService projectService;
    private final UserDirectory userDirectory;
    private final MessageSource messageSource;

    /**
     * 分页查询全部项目，支持关键字与属主用户筛选。
     */
    @GetMapping
    public Result<PageResult<AdminProjectVO>> page(
            @RequestParam(value = "page", required = false) Integer page,
            @RequestParam(value = "size", required = false) Integer size,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "ownerUserId", required = false) Long ownerUserId) {
        PageResult<AdminProjectRow> rows = projectService.listAll(new ProjectPageQuery(page, size, keyword),
                ownerUserId);
        List<Long> ownerIds = rows.list().stream().map(AdminProjectRow::ownerUserId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, String> usernames = userDirectory.findUsernames(ownerIds);
        String unknown = messageSource.getMessage("admin.project.unknown_owner", null, "Unknown user",
                LocaleContextHolder.getLocale());
        List<AdminProjectVO> list = rows.list().stream().map(row -> new AdminProjectVO(
                row.id(),
                row.name(),
                row.ownerUserId(),
                usernames.getOrDefault(row.ownerUserId(), unknown),
                row.initStatus(),
                row.sessionCount(),
                row.createTime(),
                row.updateTime())).toList();
        return Result.ok(new PageResult<>(rows.total(), rows.page(), rows.size(), list));
    }

    /**
     * 只读查询项目详情与会话列表。
     */
    @GetMapping("/{id}")
    public Result<AdminProjectDetailVO> detail(@PathVariable("id") Long id) {
        AdminProjectDetail detail = projectService.getAny(id);
        Map<Long, String> usernames = userDirectory.findUsernames(List.of(detail.ownerUserId()));
        String unknown = messageSource.getMessage("admin.project.unknown_owner", null, "Unknown user",
                LocaleContextHolder.getLocale());
        String username = usernames.getOrDefault(detail.ownerUserId(), unknown);
        List<SessionVO> sessions = detail.sessions() == null ? List.of() : detail.sessions();
        return Result.ok(new AdminProjectDetailVO(
                detail.id(),
                detail.name(),
                detail.description(),
                detail.initSource(),
                detail.initStatus(),
                detail.sessionCount(),
                detail.createTime(),
                detail.updateTime(),
                new OwnerVO(detail.ownerUserId(), username),
                sessions));
    }
}
