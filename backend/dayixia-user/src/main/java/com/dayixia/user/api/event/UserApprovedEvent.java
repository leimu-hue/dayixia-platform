package com.dayixia.user.api.event;

/**
 * 用户审核通过事件（事务提交后发布）。
 *
 * @param userId 被审核用户 ID
 */
public record UserApprovedEvent(Long userId) {
}
