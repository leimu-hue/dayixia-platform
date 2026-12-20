package com.dayixia.ai.workspace.api;

import java.util.Collection;
import java.util.Map;

/**
 * 会话技能冻结核对与失效契约。
 */
public interface SessionSkillService {

    /**
     * 解析并冻结会话使用的技能版本：已有有效冻结直接复用，否则锁定当前发布版本并写入或刷新冻结记录。
     *
     * @param sessionId          会话 ID
     * @param skillName          技能名称
     * @param mountedSkillNames  当前智能体挂载的技能名集合
     * @return 冻结版本 ID
     */
    Long resolveVersion(Long sessionId, String skillName, Collection<String> mountedSkillNames);

    /**
     * 查询会话有效冻结技能的描述快照。
     *
     * @param sessionId 会话 ID
     * @param skillIds  技能 ID 集合
     * @return 技能 ID 到冻结描述的映射
     */
    Map<Long, String> pinnedDescriptions(Long sessionId, Collection<Long> skillIds);

    /**
     * 核对会话有效冻结，将已删除、停用、未挂载或版本过期的冻结条件失效并发布失效事件。
     *
     * @param sessionId         会话 ID
     * @param mountedSkillNames 当前智能体挂载的技能名集合
     */
    void reconcile(Long sessionId, Collection<String> mountedSkillNames);

    /**
     * 按技能维度条件失效全部会话的有效冻结，并为进行中会话发布失效事件。
     *
     * @param skillId   技能 ID
     * @param skillName 技能名称
     * @param reason    失效原因代码
     */
    void invalidateBySkill(Long skillId, String skillName, String reason);

    /**
     * 逻辑删除指定会话的技能冻结记录。
     *
     * @param sessionIds 会话 ID 集合
     */
    void removeForSessions(Collection<Long> sessionIds);

    /**
     * 版本清理后标记历史只读会话有效冻结过期，不写通知、不发布事件。
     *
     * @param skillId    技能 ID
     * @param versionIds 已清理版本 ID
     */
    void invalidateExpiredVersions(Long skillId, Collection<Long> versionIds);
}
