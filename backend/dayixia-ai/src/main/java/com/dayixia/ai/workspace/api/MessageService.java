package com.dayixia.ai.workspace.api;

import com.dayixia.ai.agent.api.model.AgentSpec;
import com.dayixia.ai.runtime.api.model.ChatStep;
import com.dayixia.ai.workspace.api.model.*;
import com.dayixia.ai.workspace.api.enums.MessageStatus;
import com.dayixia.ai.workspace.entity.AiContextSnapshot;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * 消息领域契约。
 */
public interface MessageService {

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
     * 将一轮运行时步骤落库为模型输出与工具结果消息，并更新会话最近消息时间。
     *
     * @param sessionId 会话 ID
     * @param userId    当前登录用户 ID
     * @param agent     本轮解析的运行时智能体契约
     * @param steps     运行时步骤列表
     */
    void appendSteps(Long sessionId, Long userId, AgentSpec agent, List<ChatStep> steps);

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
     * 按内容版本条件更新流式模型输出的内容与版本号。
     *
     * @param messageId       消息 ID
     * @param expectedVersion 期望的当前内容版本号
     * @param content         最新内容
     * @return 条件更新成功返回 true
     */
    boolean updateStreamingContent(Long messageId, long expectedVersion, String content);

    /**
     * 将流式模型输出条件更新为终态状态。
     *
     * @param messageId      消息 ID
     * @param content        最终内容；null 表示不改正文
     * @param terminalStatus 终态状态（SUCCESS / FAILED）
     */
    void finishStreamingMessage(Long messageId, String content, MessageStatus terminalStatus);

    /**
     * 加载模型上下文窗口：当前快照摘要与覆盖边界之后的完整回合历史，按回合数、token 预算与技能重读规则裁剪。
     *
     * @param sessionId          会话 ID
     * @param beforeMessageId    仅加载该消息 ID 之前的记录，可为 null
     * @param maxTurns           最大完整回合数
     * @param maxTokens          token 预算
     * @param toolResultMaxBytes 普通工具结果截断字节上限
     * @param mountedSkillNames  当前智能体挂载的技能名集合
     * @return 摘要与按时间排序的历史项
     */
    ChatHistoryWindow loadModelContext(Long sessionId, Long beforeMessageId, int maxTurns, int maxTokens,
                                       int toolResultMaxBytes, Collection<String> mountedSkillNames);

    /**
     * 追加上下文快照并更新会话当前快照指针。
     *
     * @param sessionId              会话 ID
     * @param userId                 当前登录用户 ID
     * @param coveredThroughMessageId 覆盖到的最后一条消息 ID
     * @param summary                摘要正文
     * @param modelId                摘要模型 ID
     * @param modelName              摘要模型名称
     * @return 已持久化上下文快照
     */
    AiContextSnapshot appendContextSnapshot(Long sessionId, Long userId, Long coveredThroughMessageId, String summary,
                                            Long modelId, String modelName);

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
     * @param sessionId       会话 ID
     * @param clientMessageId 幂等键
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
