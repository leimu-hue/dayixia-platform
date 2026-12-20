package com.dayixia.server.chat.web;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.OperatorProvider;
import com.dayixia.common.Result;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.server.chat.ProjectChatService;
import com.dayixia.server.chat.model.MessageSendResult;
import com.dayixia.server.chat.model.SendMessageRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 发送消息控制器：绑定路径参数、请求体与当前登录用户并委托 ProjectChatService。
 */
@RestController
@RequestMapping("/api/projects/{id}/sessions/{sid}/messages")
@RequiredArgsConstructor
public class ProjectChatController {

    private final ProjectChatService projectChatService;
    private final OperatorProvider operatorProvider;

    /**
     * 发送一条用户消息并同步完成一轮对话。
     */
    @PostMapping
    public Result<MessageSendResult> send(@PathVariable("id") Long projectId,
                                          @PathVariable("sid") Long sessionId,
                                          @RequestBody(required = false) SendMessageRequest request) {
        Long userId = operatorProvider.currentUserId();
        if (userId == null || userId <= 0) {
            throw new BusinessException(ErrorCode.NOT_LOGGED_IN);
        }
        return Result.ok(projectChatService.send(userId, projectId, sessionId,
                request == null ? null : request.content(),
                request == null ? null : request.clientMessageId()));
    }
}
