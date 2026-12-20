package com.dayixia.ai.workspace.service;

import com.dayixia.ai.skill.api.event.SkillDeletedEvent;
import com.dayixia.ai.skill.api.event.SkillDisabledEvent;
import com.dayixia.ai.workspace.api.SessionSkillService;
import com.dayixia.ai.workspace.api.enums.SessionSkillInvalidReason;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 监听技能停用 / 删除事件，同步失效全部会话冻结并发布会话失效事件。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SkillLifecycleEventListener {

    private final SessionSkillService sessionSkillService;

    /**
     * 技能停用后失效冻结。
     *
     * @param event 技能停用事件
     */
    @EventListener
    public void onSkillDisabled(SkillDisabledEvent event) {
        if (event == null) {
            return;
        }
        log.info("Invalidating session skill pins after disable skillId={}", event.skillId());
        sessionSkillService.invalidateBySkill(event.skillId(), event.skillName(),
                SessionSkillInvalidReason.SKILL_DISABLED.code());
    }

    /**
     * 技能删除后失效冻结。
     *
     * @param event 技能删除事件
     */
    @EventListener
    public void onSkillDeleted(SkillDeletedEvent event) {
        if (event == null) {
            return;
        }
        log.info("Invalidating session skill pins after delete skillId={}", event.skillId());
        sessionSkillService.invalidateBySkill(event.skillId(), event.skillName(),
                SessionSkillInvalidReason.SKILL_DELETED.code());
    }
}
