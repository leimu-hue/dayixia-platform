package com.dayixia.server.message;

import com.dayixia.common.i18n.MessageHelper;
import com.dayixia.common.i18n.MessageKeys;
import com.dayixia.message.api.MessageService;
import com.dayixia.message.api.enums.MessageBizType;
import com.dayixia.message.api.enums.MessageChannel;
import com.dayixia.user.api.UserDirectory;
import com.dayixia.user.api.event.UserApprovedEvent;
import com.dayixia.user.api.event.UserRegisteredEvent;
import com.dayixia.user.api.event.UserRejectedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;

/**
 * 用户审核相关事件监听：业务事务提交后编排平台消息写入与管理员提醒自动已读。
 *
 * <p>监听使用事务提交后阶段执行，消息处理失败只记录错误日志，不反向影响注册与审核结果。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UserReviewMessageListener {

    private final UserDirectory userDirectory;
    private final MessageService messageService;
    private final MessageHelper messageHelper;

    /**
     * 新用户注册成功后通知全部正常状态管理员。
     *
     * @param event 注册事件
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onUserRegistered(UserRegisteredEvent event) {
        try {
            List<Long> adminIds = userDirectory.findNormalAdminIds();
            if (adminIds == null || adminIds.isEmpty()) {
                log.debug("No normal admins to notify for registered user userId={}", event.userId());
                return;
            }
            String title = messageHelper.get(MessageKeys.MESSAGE_USER_REVIEW_PENDING_TITLE);
            String content = messageHelper.get(MessageKeys.MESSAGE_USER_REVIEW_PENDING_CONTENT,
                    event.username());
            messageService.createForUsers(adminIds, MessageChannel.PLATFORM,
                    MessageBizType.USER_REVIEW_PENDING.code(), event.userId(), title, content);
        } catch (RuntimeException e) {
            log.error("Failed to create pending-review messages registeredUserId={}", event.userId(), e);
        }
    }

    /**
     * 审核通过后通知用户本人，并把全部管理员针对该用户的待审核提醒标记已读。
     *
     * @param event 审核通过事件
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onUserApproved(UserApprovedEvent event) {
        try {
            String title = messageHelper.get(MessageKeys.MESSAGE_USER_APPROVED_TITLE);
            String content = messageHelper.get(MessageKeys.MESSAGE_USER_APPROVED_CONTENT);
            messageService.createForUser(event.userId(), MessageChannel.PLATFORM,
                    MessageBizType.USER_APPROVED.code(), event.userId(), title, content);
            messageService.markBizRead(MessageChannel.PLATFORM,
                    MessageBizType.USER_REVIEW_PENDING.code(), event.userId());
        } catch (RuntimeException e) {
            log.error("Failed to handle approved-user messages userId={}", event.userId(), e);
        }
    }

    /**
     * 审核驳回后把全部管理员针对该用户的待审核提醒标记已读，不生成新消息。
     *
     * @param event 审核驳回事件
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onUserRejected(UserRejectedEvent event) {
        try {
            messageService.markBizRead(MessageChannel.PLATFORM,
                    MessageBizType.USER_REVIEW_PENDING.code(), event.userId());
        } catch (RuntimeException e) {
            log.error("Failed to handle rejected-user messages userId={}", event.userId(), e);
        }
    }
}
