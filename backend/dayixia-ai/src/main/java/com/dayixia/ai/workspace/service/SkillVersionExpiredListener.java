package com.dayixia.ai.workspace.service;

import com.dayixia.ai.skill.api.event.SkillVersionsExpiredEvent;
import com.dayixia.ai.workspace.api.SessionSkillService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 监听技能历史版本清理事件，将历史只读会话的有效冻结标记为过期。
 */
@Component
@RequiredArgsConstructor
public class SkillVersionExpiredListener {

    private final SessionSkillService sessionSkillService;

    /**
     * 标记历史会话冻结版本过期，不写通知。
     *
     * @param event 技能版本清理事件
     */
    @EventListener
    public void onVersionsExpired(SkillVersionsExpiredEvent event) {
        if (event == null) {
            return;
        }
        sessionSkillService.invalidateExpiredVersions(event.skillId(), event.versionIds());
    }
}
