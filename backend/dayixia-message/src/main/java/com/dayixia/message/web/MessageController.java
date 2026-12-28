package com.dayixia.message.web;

import com.dayixia.common.PageResult;
import com.dayixia.common.Result;
import com.dayixia.common.annotation.CurrentUser;
import com.dayixia.message.api.MessageService;
import com.dayixia.message.api.model.MessageVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 当前登录用户的平台消息接口。
 */
@RestController
@RequestMapping("/api/messages")
@RequiredArgsConstructor
public class MessageController {

    private final MessageService messageService;

    /**
     * 分页查询当前用户的平台消息，按创建时间倒序。
     */
    @GetMapping
    public Result<PageResult<MessageVO>> page(@CurrentUser Long userId,
                                              @RequestParam(defaultValue = "1") int page,
                                              @RequestParam(defaultValue = "10") int size) {
        return Result.ok(messageService.pageForUser(userId, page, size));
    }

    /**
     * 查询当前用户的平台消息未读数。
     */
    @GetMapping("/unread-count")
    public Result<Long> unreadCount(@CurrentUser Long userId) {
        return Result.ok(messageService.countUnread(userId));
    }

    /**
     * 标记当前用户的一条消息已读。
     */
    @PostMapping("/{id}/read")
    public Result<Void> markRead(@CurrentUser Long userId, @PathVariable("id") Long id) {
        messageService.markRead(userId, id);
        return Result.ok();
    }

    /**
     * 标记当前用户的全部未读消息已读。
     */
    @PostMapping("/read-all")
    public Result<Void> markAllRead(@CurrentUser Long userId) {
        messageService.markAllRead(userId);
        return Result.ok();
    }
}
