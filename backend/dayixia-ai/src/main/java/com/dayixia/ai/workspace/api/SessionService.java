package com.dayixia.ai.workspace.api;

import com.dayixia.ai.workspace.api.model.SessionDeleteResult;
import com.dayixia.ai.workspace.api.model.SessionRef;
import com.dayixia.ai.workspace.api.model.SessionVO;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 会话领域契约。
 */
public interface SessionService extends SessionStateQuery {

    /**
     * 按进行中优先、最近更新倒序查询项目会话列表。
     *
     * @param ownerUserId 项目属主用户 ID
     * @param projectId   项目 ID
     * @return 会话出参列表
     */
    List<SessionVO> listByProject(Long ownerUserId, Long projectId);

    /**
     * 创建或复用进行中会话：存在空会话直接复用，否则将旧进行中会话降级为历史并新建。
     *
     * @param ownerUserId 项目属主用户 ID
     * @param projectId   项目 ID
     * @return 进行中会话出参
     */
    SessionVO createOrReuseActive(Long ownerUserId, Long projectId);

    /**
     * 修改会话标题。
     *
     * @param ownerUserId 项目属主用户 ID
     * @param projectId   项目 ID
     * @param sessionId   会话 ID
     * @param title       新标题
     * @return 修改后的会话出参
     */
    SessionVO rename(Long ownerUserId, Long projectId, Long sessionId, String title);

    /**
     * 逻辑删除会话并保证项目仍存在进行中会话；删除进行中会话时自动新建空会话。
     *
     * @param ownerUserId 项目属主用户 ID
     * @param projectId   项目 ID
     * @param sessionId   会话 ID
     * @return 删除后项目进行中会话 ID
     */
    SessionDeleteResult deleteAndEnsureActive(Long ownerUserId, Long projectId, Long sessionId);

    /**
     * 校验会话归属与进行中状态并返回引用。
     *
     * @param ownerUserId 项目属主用户 ID
     * @param projectId   项目 ID
     * @param sessionId   会话 ID
     * @return 进行中会话引用
     */
    SessionRef requireActive(Long ownerUserId, Long projectId, Long sessionId);

    /**
     * 校验会话属于当前用户的项目。
     *
     * @param ownerUserId 项目属主用户 ID
     * @param projectId   项目 ID
     * @param sessionId   会话 ID
     */
    void requireOwnedSession(Long ownerUserId, Long projectId, Long sessionId);

    /**
     * 原子抢占会话生成标志；过期未释放的标志可回收并标记流式消息失败。
     *
     * @param sessionId  会话 ID
     * @param now        当前时间
     * @param staleAfter 生成标志过期阈值
     * @return 抢占成功返回 true
     */
    boolean tryAcquireGenerating(Long sessionId, LocalDateTime now, Duration staleAfter);

    /**
     * 按抢占时间条件释放会话生成标志，避免释放被其他调用回收后又重新抢占的标志。
     *
     * @param sessionId  会话 ID
     * @param acquiredAt 本次抢占时间
     */
    void releaseGenerating(Long sessionId, LocalDateTime acquiredAt);
}
