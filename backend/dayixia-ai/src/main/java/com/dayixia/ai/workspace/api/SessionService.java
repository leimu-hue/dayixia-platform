package com.dayixia.ai.workspace.api;

import com.dayixia.ai.workspace.api.enums.MessageStatus;
import com.dayixia.ai.workspace.api.model.*;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 会话领域契约：会话管理、消息读写、平台通知、事件仓储与压缩入口统一入口。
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
     * @param token      统一凭证授予按会话生成领域返回的请求凭证
     * @param now        同一授予结果的秒级授予时间
     * @param staleAfter 生成标志过期阈值
     * @return 抢占成功返回 true
     */
    boolean tryAcquireGenerating(Long sessionId, String token, LocalDateTime now, Duration staleAfter);

    /**
     * 按本次持有者凭证条件释放会话生成标志，避免旧请求释放已被回收或接管的标志。
     *
     * @param sessionId 会话 ID
     * @param token     本次抢占写入的持有者凭证
     */
    void releaseGenerating(Long sessionId, String token);

    /**
     * 追加用户输入消息并更新会话最近消息时间；默认标题会话按输入前 20 个码点自动生成标题。
     *
     * @param sessionId       会话 ID
     * @param userId          当前登录用户 ID
     * @param content         用户输入正文
     * @param clientMessageId 可选幂等键；空白时由服务端生成
     * @return 追加结果；同一会话幂等键冲突时返回已有消息并标记 duplicate
     */
    UserAppendResult appendUser(Long sessionId, Long userId, String content, String clientMessageId);

    /**
     * 追加平台通知消息。
     *
     * @param sessionId    会话 ID
     * @param userId       当前登录用户 ID
     * @param noticeType   通知子类型代码
     * @param noticeData   通知结构化 JSON 文本
     * @param content      通知正文
     * @param status       消息状态；null 按成功处理
     * @param errorCode    错误码
     * @param errorMessage 错误信息
     */
    void appendPlatformNotice(Long sessionId, Long userId, String noticeType, String noticeData, String content,
                              MessageStatus status, int errorCode, String errorMessage);

    /**
     * 批量追加会话技能失效通知，会话缺失或已删除时跳过并记日志。
     *
     * @param notices 失效通知列表
     */
    void appendSkillInvalidationNotices(List<SkillInvalidationNotice> notices);

    /**
     * 按消息 ID 倒序游标分页查询会话消息，返回时按时间正序排列。
     *
     * @param sessionId          会话 ID
     * @param beforeId           仅查询该消息 ID 之前的记录，可为 null
     * @param size               页大小
     * @param toolResultMaxBytes 工具结果展示截断字节上限
     * @return 消息分页结果
     */
    MessagePage listBySession(Long sessionId, Long beforeId, int size, int toolResultMaxBytes);

    /**
     * 按幂等键回放该轮次用户输入及后续消息，不跨入下一条用户输入。
     *
     * @param sessionId          会话 ID
     * @param clientMessageId    幂等键
     * @param toolResultMaxBytes 工具结果展示截断字节上限
     * @return 该轮次消息列表；用户消息不存在返回空列表
     */
    List<MessageVO> replayByIdempotencyKey(Long sessionId, String clientMessageId, int toolResultMaxBytes);

    /**
     * 更新会话最近消息时间。
     *
     * @param sessionId   会话 ID
     * @param messageTime 消息时间；null 按当前时间处理
     */
    void touchLastMessageAt(Long sessionId, LocalDateTime messageTime);
}
