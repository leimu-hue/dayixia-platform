package com.dayixia.ai.workspace.web;

import com.dayixia.ai.runtime.config.ChatProperties;
import com.dayixia.ai.workspace.api.MessageService;
import com.dayixia.ai.workspace.api.SessionService;
import com.dayixia.ai.workspace.api.model.*;
import com.dayixia.common.Constants;
import com.dayixia.common.Result;
import com.dayixia.common.annotation.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 用户侧会话与消息历史查询控制器。
 */
@RestController
@RequestMapping("/api/projects/{id}/sessions")
@RequiredArgsConstructor
public class SessionController {

    private static final int DEFAULT_MESSAGE_PAGE_SIZE = 50;

    private final SessionService sessionService;
    private final MessageService messageService;
    private final ChatProperties chatProperties;

    /**
     * 查询项目会话列表。
     */
    @GetMapping
    public Result<List<SessionVO>> list(@CurrentUser Long userId,
                                        @PathVariable("id") Long projectId) {
        return Result.ok(sessionService.listByProject(userId, projectId));
    }

    /**
     * 创建或复用进行中会话。
     */
    @PostMapping
    public Result<SessionVO> create(@CurrentUser Long userId,
                                    @PathVariable("id") Long projectId) {
        return Result.ok(sessionService.createOrReuseActive(userId, projectId));
    }

    /**
     * 修改会话标题。
     */
    @PutMapping("/{sid}")
    public Result<SessionVO> rename(@CurrentUser Long userId,
                                    @PathVariable("id") Long projectId,
                                    @PathVariable("sid") Long sessionId,
                                    @RequestBody(required = false) SessionRenameRequest request) {
        return Result.ok(sessionService.rename(userId, projectId, sessionId,
                request == null ? null : request.title()));
    }

    /**
     * 删除会话并保证项目存在进行中会话。
     */
    @DeleteMapping("/{sid}")
    public Result<SessionDeleteResult> delete(@CurrentUser Long userId,
                                             @PathVariable("id") Long projectId,
                                             @PathVariable("sid") Long sessionId) {
        return Result.ok(sessionService.deleteAndEnsureActive(userId, projectId, sessionId));
    }

    /**
     * 游标分页查询会话消息。
     */
    @GetMapping("/{sid}/messages")
    public Result<MessagePage> messages(@CurrentUser Long userId,
                                        @PathVariable("id") Long projectId,
                                        @PathVariable("sid") Long sessionId,
                                        @RequestParam(value = "beforeId", required = false) Long beforeId,
                                        @RequestParam(value = "size", required = false) Integer size) {
        sessionService.requireOwnedSession(userId, projectId, sessionId);
        int pageSize = size == null ? DEFAULT_MESSAGE_PAGE_SIZE
                : Math.clamp(size, 1, Constants.MAX_PAGE_SIZE);
        return Result.ok(messageService.listBySession(sessionId, beforeId, pageSize,
                chatProperties.toolResultMaxBytes()));
    }
}
