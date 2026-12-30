package com.dayixia.ai.workspace.service;

import com.dayixia.ai.workspace.api.SessionService;
import com.dayixia.ai.workspace.api.event.SkillInvalidatedEvent;
import com.dayixia.ai.workspace.api.model.SkillInvalidationNotice;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 监听会话技能失效事件，同步写入 SKILL_INVALIDATED 平台通知。
 */
@Component
@RequiredArgsConstructor
public class SkillInvalidationNoticeListener {

    private final SessionService sessionService;

    /**
     * 写入失效通知；异常向上传播以回滚冻结与事件发布所在事务。
     *
     * @param event 会话技能失效事件
     */
    @EventListener
    public void onSkillInvalidated(SkillInvalidatedEvent event) {
        if (event == null) {
            return;
        }
        sessionService.appendSkillInvalidationNotices(List.of(new SkillInvalidationNotice(
                event.sessionId(),
                event.skillId(),
                event.skillName(),
                event.versionId(),
                event.revision(),
                event.reason())));
    }
}
