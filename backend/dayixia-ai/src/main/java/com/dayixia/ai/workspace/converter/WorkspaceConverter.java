package com.dayixia.ai.workspace.converter;

import com.dayixia.ai.runtime.api.enums.ChatHistoryItemType;
import com.dayixia.ai.skill.api.model.SkillVersionFileVO;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.ai.skill.entity.AiSkillFile;
import com.dayixia.ai.skill.api.model.SkillUseMeta;
import com.dayixia.ai.workspace.api.enums.MessageStatus;
import com.dayixia.ai.workspace.api.enums.MessageType;
import com.dayixia.ai.workspace.api.enums.ModelUsageType;
import com.dayixia.ai.workspace.api.enums.PlatformNoticeType;
import com.dayixia.ai.workspace.api.enums.ProjectInitSource;
import com.dayixia.ai.workspace.api.enums.ProjectInitStatus;
import com.dayixia.ai.workspace.api.enums.SessionSkillInvalidReason;
import com.dayixia.ai.workspace.api.enums.SessionSkillStatus;
import com.dayixia.ai.workspace.api.enums.SessionStatus;
import com.dayixia.ai.workspace.api.enums.TokenUsageSource;
import com.dayixia.ai.workspace.api.model.AdminProjectDetail;
import com.dayixia.ai.workspace.api.model.AdminProjectRow;
import com.dayixia.ai.workspace.api.model.HistoryMessage;
import com.dayixia.ai.workspace.api.model.MessageToolCallVO;
import com.dayixia.ai.workspace.api.model.MessageVO;
import com.dayixia.ai.workspace.api.model.ProjectDetail;
import com.dayixia.ai.workspace.api.model.ProjectSummary;
import com.dayixia.ai.workspace.api.model.SessionRef;
import com.dayixia.ai.workspace.api.model.SessionStateRef;
import com.dayixia.ai.workspace.api.model.SessionVO;
import com.dayixia.ai.workspace.entity.AiContextSnapshot;
import com.dayixia.ai.workspace.entity.AiMessage;
import com.dayixia.ai.workspace.entity.AiModelUsageEvent;
import com.dayixia.ai.workspace.entity.AiProject;
import com.dayixia.ai.workspace.entity.AiSession;
import com.dayixia.ai.workspace.entity.AiSessionSkill;
import com.dayixia.ai.workspace.entity.AiWorkspace;
import com.dayixia.ai.workspace.support.Utf8Truncation;
import com.dayixia.ai.workspace.support.WorkspaceMessageCodec;
import com.dayixia.common.mapping.MappingSupport;
import org.mapstruct.BeanMapping;
import org.mapstruct.InjectionStrategy;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.Named;
import org.mapstruct.ReportingPolicy;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 工作区实体、出参与内部投影转换（MapStruct）。
 *
 * <p>转换器不读数据库、不做业务校验；时间、枚举库值、空值兜底与 JSON 字段解析统一在此收口。
 * 写入实体与局部更新实体同样由本转换器构造，服务层只负责校验、计算与事务编排。
 */
@Mapper(componentModel = "spring", uses = WorkspaceMessageCodec.class,
        injectionStrategy = InjectionStrategy.CONSTRUCTOR, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface WorkspaceConverter extends MappingSupport {

    /**
     * 会话实体转出参。
     *
     * @param session 会话实体
     * @return 会话出参
     */
    @Mapping(target = "title", source = "session.title", qualifiedByName = "nullToEmpty")
    @Mapping(target = "status", source = "session.status", qualifiedByName = "sessionStatusCode")
    @Mapping(target = "lastMessageAt", source = "session.lastMessageAt", qualifiedByName = "formatNullableTime")
    @Mapping(target = "createTime", source = "session.createTime", qualifiedByName = "formatTime")
    @Mapping(target = "updateTime", source = "session.updateTime", qualifiedByName = "formatTime")
    SessionVO toSessionVO(AiSession session);

    /**
     * 消息实体转出参；工具结果按字节上限截断并标记截断状态。
     *
     * @param message            消息实体
     * @param toolResultMaxBytes 工具结果展示字节上限
     * @return 消息出参
     */
    @Mapping(target = "type", source = "message.messageType", qualifiedByName = "messageTypeCode")
    @Mapping(target = "noticeType", expression = "java(noticeType(message))")
    @Mapping(target = "noticeData", source = "message.noticeData")
    @Mapping(target = "content", expression = "java(messageContent(message, toolResultMaxBytes))")
    @Mapping(target = "status", source = "message.status", qualifiedByName = "messageStatusCode")
    @Mapping(target = "toolName", source = "message.toolName", qualifiedByName = "nullToEmpty")
    @Mapping(target = "toolCalls", source = "message.toolCalls")
    @Mapping(target = "agentName", expression = "java(agentName(message))")
    @Mapping(target = "modelName", expression = "java(modelName(message))")
    @Mapping(target = "tokenCount", source = "message.tokenCount", qualifiedByName = "zeroIfNullInteger")
    @Mapping(target = "errorCode", source = "message.errorCode", qualifiedByName = "zeroIfNullInteger")
    @Mapping(target = "errorMessage", source = "message.errorMessage", qualifiedByName = "nullToEmpty")
    @Mapping(target = "skillId", source = "message.skillId", qualifiedByName = "zeroIfNullLong")
    @Mapping(target = "skillName", source = "message.skillName", qualifiedByName = "nullToEmpty")
    @Mapping(target = "skillVersionId", source = "message.skillVersionId", qualifiedByName = "zeroIfNullLong")
    @Mapping(target = "skillRevision", source = "message.skillRevision", qualifiedByName = "zeroIfNullInteger")
    @Mapping(target = "truncated", expression = "java(isMessageTruncated(message, toolResultMaxBytes))")
    @Mapping(target = "createTime", source = "message.createTime", qualifiedByName = "formatTime")
    MessageVO toMessageVO(AiMessage message, int toolResultMaxBytes);

    /**
     * 消息实体转模型上下文历史项。
     *
     * @param row        消息实体
     * @param kind       历史项类型
     * @param content    历史项内容
     * @param toolCalls  工具调用列表
     * @param toolCallId 工具调用 ID
     * @param toolName   工具名
     * @param fullContent 是否完整内容（不做截断）
     * @param noticeType 系统通知类型
     * @param noticeData 系统通知结构化数据
     * @return 内部历史投影
     */
    @Mapping(target = "id", source = "row.id")
    @Mapping(target = "kind", source = "kind")
    @Mapping(target = "content", source = "content")
    @Mapping(target = "toolCalls", source = "toolCalls")
    @Mapping(target = "toolCallId", source = "toolCallId")
    @Mapping(target = "toolName", source = "toolName")
    @Mapping(target = "fullContent", source = "fullContent")
    @Mapping(target = "noticeType", source = "noticeType")
    @Mapping(target = "noticeData", source = "noticeData")
    @Mapping(target = "skillId", source = "row.skillId", qualifiedByName = "zeroIfNullLong")
    @Mapping(target = "skillName", source = "row.skillName", qualifiedByName = "nullToEmpty")
    @Mapping(target = "skillVersionId", source = "row.skillVersionId", qualifiedByName = "zeroIfNullLong")
    @Mapping(target = "skillRevision", source = "row.skillRevision", qualifiedByName = "zeroIfNullInteger")
    HistoryMessage toHistoryMessage(AiMessage row, ChatHistoryItemType kind, String content,
                                    List<MessageToolCallVO> toolCalls, String toolCallId, String toolName,
                                    boolean fullContent, String noticeType, Map<String, Object> noticeData);

    /**
     * 项目实体转用户侧分页摘要。
     *
     * @param project      项目实体
     * @param sessionCount 会话数量
     * @return 项目摘要
     */
    @Mapping(target = "initStatus", source = "project.initStatus", qualifiedByName = "initStatusCode")
    @Mapping(target = "initSource", source = "project.initSource", qualifiedByName = "initSourceCode")
    @Mapping(target = "sessionCount", expression = "java((int) sessionCount)")
    @Mapping(target = "createTime", source = "project.createTime", qualifiedByName = "formatTime")
    @Mapping(target = "updateTime", source = "project.updateTime", qualifiedByName = "formatTime")
    ProjectSummary toProjectSummary(AiProject project, long sessionCount);

    /**
     * 项目实体转用户侧详情。
     *
     * @param project         项目实体
     * @param sessionCount    会话数量
     * @param activeSessionId 当前进行中会话 ID，可为 null
     * @param initError       已本地化的导入失败文案
     * @return 项目详情
     */
    @Mapping(target = "initSource", source = "project.initSource", qualifiedByName = "initSourceCode")
    @Mapping(target = "initStatus", source = "project.initStatus", qualifiedByName = "initStatusCode")
    @Mapping(target = "sessionCount", expression = "java((int) sessionCount)")
    @Mapping(target = "activeSessionId", source = "activeSessionId")
    @Mapping(target = "initErrorCode", source = "project.initErrorCode", qualifiedByName = "zeroIfNullInteger")
    @Mapping(target = "initError", source = "initError")
    @Mapping(target = "createTime", source = "project.createTime", qualifiedByName = "formatTime")
    @Mapping(target = "updateTime", source = "project.updateTime", qualifiedByName = "formatTime")
    ProjectDetail toProjectDetail(AiProject project, long sessionCount, Long activeSessionId, String initError);

    /**
     * 项目实体转管理端分页行。
     *
     * @param project      项目实体
     * @param ownerUserId  属主用户 ID
     * @param sessionCount 会话数量
     * @return 管理端项目分页行
     */
    @Mapping(target = "ownerUserId", source = "ownerUserId")
    @Mapping(target = "initStatus", source = "project.initStatus", qualifiedByName = "initStatusCode")
    @Mapping(target = "sessionCount", expression = "java((int) sessionCount)")
    @Mapping(target = "createTime", source = "project.createTime", qualifiedByName = "formatTime")
    @Mapping(target = "updateTime", source = "project.updateTime", qualifiedByName = "formatTime")
    AdminProjectRow toAdminProjectRow(AiProject project, Long ownerUserId, long sessionCount);

    /**
     * 项目实体转管理端详情。
     *
     * @param project     项目实体
     * @param ownerUserId 属主用户 ID
     * @param sessions    会话列表
     * @return 管理端项目详情
     */
    @Mapping(target = "initSource", source = "project.initSource", qualifiedByName = "initSourceCode")
    @Mapping(target = "initStatus", source = "project.initStatus", qualifiedByName = "initStatusCode")
    @Mapping(target = "sessionCount", expression = "java(sessions == null ? 0 : sessions.size())")
    @Mapping(target = "ownerUserId", source = "ownerUserId")
    @Mapping(target = "createTime", source = "project.createTime", qualifiedByName = "formatTime")
    @Mapping(target = "updateTime", source = "project.updateTime", qualifiedByName = "formatTime")
    @Mapping(target = "sessions", source = "sessions")
    AdminProjectDetail toAdminProjectDetail(AiProject project, Long ownerUserId, List<SessionVO> sessions);

    /**
     * 会话实体转进行中引用。
     *
     * @param session   会话实体
     * @param projectId 项目 ID
     * @return 进行中会话引用
     */
    @Mapping(target = "sessionId", source = "session.id")
    @Mapping(target = "projectId", source = "projectId")
    @Mapping(target = "channelAccountId", source = "session.channelAccountId")
    @Mapping(target = "status", source = "session.status")
    SessionRef toSessionRef(AiSession session, Long projectId);

    /**
     * 会话实体转状态投影。
     *
     * @param session 会话实体
     * @return 会话状态投影
     */
    @Mapping(target = "sessionId", source = "session.id")
    @Mapping(target = "status", source = "session.status")
    SessionStateRef toSessionStateRef(AiSession session);

    /**
     * 构造待插入的用户工作区实体。
     *
     * @param ownerUserId 属主用户 ID
     * @param name        工作区名称
     * @return 未持久化工作区实体
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "ownerUserId", source = "ownerUserId")
    @Mapping(target = "name", source = "name")
    AiWorkspace newWorkspace(Long ownerUserId, String name);

    /**
     * 构造待插入的项目实体，并初始化导入与清理状态字段。
     *
     * @param workspaceId      工作区 ID
     * @param channelAccountId 入口渠道账号 ID
     * @param name             项目名称
     * @param description      项目描述
     * @param initSource       初始内容来源
     * @param initStatus       初始内容状态
     * @param initSourceUrl    归一化后的来源地址，可为 null
     * @param now              当前时间
     * @return 未持久化项目实体
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "workspaceId", source = "workspaceId")
    @Mapping(target = "channelAccountId", source = "channelAccountId")
    @Mapping(target = "name", source = "name")
    @Mapping(target = "description", source = "description")
    @Mapping(target = "initSource", source = "initSource")
    @Mapping(target = "initStatus", source = "initStatus")
    @Mapping(target = "initSourceUrl", expression = "java(initSourceUrl == null ? \"\" : initSourceUrl)")
    @Mapping(target = "initErrorCode", constant = "0")
    @Mapping(target = "initErrorDetail", constant = "")
    @Mapping(target = "initAttempts", constant = "0")
    @Mapping(target = "initClaimToken", constant = "")
    @Mapping(target = "initClaimExpiresAt", source = "now")
    @Mapping(target = "dataPurgeStatus", constant = "NONE")
    @Mapping(target = "dataPurgeAttempts", constant = "0")
    @Mapping(target = "dataPurgeNextAt", source = "now")
    @Mapping(target = "dataPurgeError", constant = "")
    @Mapping(target = "dataPurgeClaimToken", constant = "")
    @Mapping(target = "dataPurgeClaimExpiresAt", source = "now")
    AiProject newProject(Long workspaceId, Long channelAccountId, String name, String description,
                         ProjectInitSource initSource, ProjectInitStatus initStatus, String initSourceUrl,
                         LocalDateTime now);

    /**
     * 构造项目改名局部更新实体。
     *
     * @param projectId   项目 ID
     * @param name        新名称
     * @param description 新描述
     * @return 仅含 ID、名称与描述的局部更新实体
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "id", source = "projectId")
    @Mapping(target = "name", source = "name")
    @Mapping(target = "description", source = "description")
    AiProject toProjectRenamePatch(Long projectId, String name, String description);

    /**
     * 构造项目逻辑删除前的待清理状态局部更新实体。
     *
     * @param now 当前时间
     * @return 仅含清理状态字段的局部更新实体
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "dataPurgeStatus", constant = "PENDING")
    @Mapping(target = "dataPurgeAttempts", constant = "0")
    @Mapping(target = "dataPurgeNextAt", source = "now")
    @Mapping(target = "dataPurgeError", constant = "")
    AiProject toProjectPurgePatch(LocalDateTime now);

    /**
     * 构造重新导入时重置状态字段的局部更新实体。
     *
     * @param projectId    项目 ID
     * @param nextAttempts 累计尝试次数
     * @return 仅含导入状态字段的局部更新实体
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "id", source = "projectId")
    @Mapping(target = "initStatus", constant = "IMPORTING")
    @Mapping(target = "initErrorCode", constant = "0")
    @Mapping(target = "initErrorDetail", constant = "")
    @Mapping(target = "initAttempts", source = "nextAttempts")
    @Mapping(target = "initClaimToken", constant = "")
    @Mapping(target = "initClaimExpiresAt", source = "now")
    AiProject toProjectRetryPatch(Long projectId, int nextAttempts, LocalDateTime now);

    /**
     * 将重试导入后的字段同步到已读取的项目实体，供构造返回详情。
     *
     * @param project      待同步的项目实体
     * @param nextAttempts 累计尝试次数
     * @param now          当前时间
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "initStatus", constant = "IMPORTING")
    @Mapping(target = "initErrorCode", constant = "0")
    @Mapping(target = "initErrorDetail", constant = "")
    @Mapping(target = "initAttempts", source = "nextAttempts")
    @Mapping(target = "initClaimToken", constant = "")
    @Mapping(target = "initClaimExpiresAt", source = "now")
    @Mapping(target = "updateTime", source = "now")
    void applyProjectRetry(@MappingTarget AiProject project, int nextAttempts, LocalDateTime now);

    /**
     * 构造待插入的会话实体并初始化默认状态。
     *
     * @param projectId        项目 ID
     * @param title            会话标题
     * @param channelAccountId 渠道账号 ID
     * @param now              当前时间
     * @return 未持久化会话实体
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "projectId", source = "projectId")
    @Mapping(target = "title", source = "title")
    @Mapping(target = "status", constant = "ACTIVE")
    @Mapping(target = "channelAccountId", source = "channelAccountId")
    @Mapping(target = "generating", constant = "false")
    @Mapping(target = "generatingSince", source = "now")
    @Mapping(target = "generatingToken", constant = "")
    @Mapping(target = "activeContextSnapshotId", constant = "0L")
    AiSession newSession(Long projectId, String title, Long channelAccountId, LocalDateTime now);

    /**
     * 构造会话状态局部更新实体。
     *
     * @param sessionId 会话 ID
     * @param status    目标状态
     * @return 仅含 ID 与状态的局部更新实体
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "id", source = "sessionId")
    @Mapping(target = "status", source = "status")
    AiSession toSessionStatusPatch(Long sessionId, SessionStatus status);

    /**
     * 构造会话标题局部更新实体。
     *
     * @param sessionId 会话 ID
     * @param title     新标题
     * @return 仅含 ID 与标题的局部更新实体
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "id", source = "sessionId")
    @Mapping(target = "title", source = "title")
    AiSession toSessionRenamePatch(Long sessionId, String title);

    /**
     * 构造生成标志局部更新实体；未赋值的生成标志或时间参数保持 null，不写入更新列。
     *
     * @param generating      目标生成标志
     * @param generatingToken 持有者凭证；空串表示释放时清空
     * @param generatingSince 抢占时间
     * @return 仅含 non-null 生成标志字段的局部更新实体
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "generating", source = "generating")
    @Mapping(target = "generatingToken", source = "generatingToken")
    @Mapping(target = "generatingSince", source = "generatingSince")
    AiSession toSessionGeneratingPatch(Boolean generating, String generatingToken, LocalDateTime generatingSince);

    /**
     * 构造会话最近消息时间局部更新实体。
     *
     * @param sessionId   会话 ID
     * @param messageTime 最近消息时间
     * @return 仅含 ID 与最近消息时间的局部更新实体
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "id", source = "sessionId")
    @Mapping(target = "lastMessageAt", source = "messageTime")
    AiSession toSessionLastMessagePatch(Long sessionId, LocalDateTime messageTime);

    /**
     * 构造会话最近消息时间与标题局部更新实体。
     *
     * @param sessionId   会话 ID
     * @param messageTime 最近消息时间
     * @param title       自动生成的标题；null 表示不改标题
     * @return 仅含 ID、最近消息时间与标题的局部更新实体
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "id", source = "sessionId")
    @Mapping(target = "lastMessageAt", source = "messageTime")
    @Mapping(target = "title", source = "title")
    AiSession toSessionLastMessageAndTitlePatch(Long sessionId, LocalDateTime messageTime, String title);

    /**
     * 构造会话当前上下文快照指针局部更新实体。
     *
     * @param sessionId  会话 ID
     * @param snapshotId 快照 ID
     * @return 仅含 ID 与当前快照指针的局部更新实体
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "id", source = "sessionId")
    @Mapping(target = "activeContextSnapshotId", source = "snapshotId")
    AiSession toSessionActiveSnapshotPatch(Long sessionId, Long snapshotId);

    /**
     * 构造消息状态局部更新实体。
     *
     * @param status 目标状态
     * @return 仅含状态的消息局部更新实体
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "status", source = "status")
    AiMessage toMessageStatusPatch(MessageStatus status);

    /**
     * 构造带默认字段的新消息实体。
     *
     * @param sessionId 会话 ID
     * @param type      消息类型
     * @return 已填充空值默认项的消息实体
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "sessionId", source = "sessionId")
    @Mapping(target = "messageType", source = "type")
    @Mapping(target = "noticeType", constant = "NONE")
    @Mapping(target = "noticeData", constant = "{}")
    @Mapping(target = "content", constant = "")
    @Mapping(target = "status", constant = "SUCCESS")
    @Mapping(target = "contentVersion", constant = "0")
    @Mapping(target = "toolCalls", constant = "[]")
    @Mapping(target = "toolCallId", constant = "")
    @Mapping(target = "toolName", constant = "")
    @Mapping(target = "skillId", constant = "0L")
    @Mapping(target = "skillVersionId", constant = "0L")
    @Mapping(target = "skillName", constant = "")
    @Mapping(target = "skillRevision", constant = "0")
    @Mapping(target = "skillDigest", constant = "")
    @Mapping(target = "skillPath", constant = "")
    @Mapping(target = "agentId", constant = "0L")
    @Mapping(target = "agentName", constant = "")
    @Mapping(target = "modelId", constant = "0L")
    @Mapping(target = "modelName", constant = "")
    @Mapping(target = "tokenCount", constant = "0")
    @Mapping(target = "clientMessageId", constant = "")
    @Mapping(target = "errorCode", constant = "0")
    @Mapping(target = "errorMessage", constant = "")
    AiMessage newMessage(Long sessionId, MessageType type);

    /**
     * 写入用户输入消息的正文与幂等键。
     *
     * @param message         待更新消息实体
     * @param content         正文
     * @param clientMessageId 幂等键
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "content", source = "content")
    @Mapping(target = "clientMessageId", source = "clientMessageId")
    void applyUserInput(@MappingTarget AiMessage message, String content, String clientMessageId);

    /**
     * 写入模型输出消息的正文、工具调用、用量与智能体 / 模型快照。
     *
     * @param message    待更新消息实体
     * @param content    正文
     * @param toolCalls  工具调用 JSON
     * @param tokenCount completion token 数，可为 null
     * @param agentId    智能体 ID
     * @param agentName  智能体名称
     * @param modelId    模型 ID
     * @param modelName  模型名称
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "content", source = "content")
    @Mapping(target = "toolCalls", source = "toolCalls")
    @Mapping(target = "tokenCount", source = "tokenCount", qualifiedByName = "zeroIfNullInteger")
    @Mapping(target = "agentId", source = "agentId")
    @Mapping(target = "agentName", source = "agentName")
    @Mapping(target = "modelId", source = "modelId")
    @Mapping(target = "modelName", source = "modelName")
    void applyModelOutput(@MappingTarget AiMessage message, String content, String toolCalls, Integer tokenCount,
                          Long agentId, String agentName, Long modelId, String modelName);

    /**
     * 写入工具结果消息的正文、调用标识与智能体 / 模型快照。
     *
     * @param message     待更新消息实体
     * @param content     正文
     * @param toolCallId  工具调用 ID
     * @param toolName    工具名
     * @param agentId     智能体 ID
     * @param agentName   智能体名称
     * @param modelId     模型 ID
     * @param modelName   模型名称
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "content", source = "content")
    @Mapping(target = "toolCallId", source = "toolCallId")
    @Mapping(target = "toolName", source = "toolName")
    @Mapping(target = "agentId", source = "agentId")
    @Mapping(target = "agentName", source = "agentName")
    @Mapping(target = "modelId", source = "modelId")
    @Mapping(target = "modelName", source = "modelName")
    void applyToolResult(@MappingTarget AiMessage message, String content, String toolCallId, String toolName,
                         Long agentId, String agentName, Long modelId, String modelName);

    /**
     * 写入技能工具结果的版本元信息快照。
     *
     * @param message 待更新消息实体
     * @param meta    技能使用元信息
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "skillId", source = "meta.skillId", qualifiedByName = "zeroIfNullLong")
    @Mapping(target = "skillVersionId", source = "meta.versionId", qualifiedByName = "zeroIfNullLong")
    @Mapping(target = "skillName", source = "meta.skillName", qualifiedByName = "nullToEmpty")
    @Mapping(target = "skillRevision", source = "meta.revision", qualifiedByName = "zeroIfNullInteger")
    @Mapping(target = "skillDigest", source = "meta.digest", qualifiedByName = "nullToEmpty")
    @Mapping(target = "skillPath", source = "meta.path", qualifiedByName = "nullToEmpty")
    void applySkillUse(@MappingTarget AiMessage message, SkillUseMeta meta);

    /**
     * 写入平台通知类型、数据、正文与失败信息。
     *
     * @param message      待更新消息实体
     * @param noticeType   通知子类型
     * @param noticeData   通知结构化 JSON
     * @param content      正文
     * @param status       状态
     * @param errorCode    错误码
     * @param errorMessage 错误信息
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "noticeType", source = "noticeType")
    @Mapping(target = "noticeData", source = "noticeData")
    @Mapping(target = "content", source = "content")
    @Mapping(target = "status", source = "status")
    @Mapping(target = "errorCode", source = "errorCode")
    @Mapping(target = "errorMessage", source = "errorMessage")
    void applyPlatformNotice(@MappingTarget AiMessage message, PlatformNoticeType noticeType, String noticeData,
                             String content, MessageStatus status, int errorCode, String errorMessage);

    /**
     * 将系统动作写入的消息操作人固定为指定非空值，跳过自动填充。
     *
     * @param message    待更新消息实体
     * @param operatorId 操作人 ID（系统动作传 0）
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "createUserId", source = "operatorId")
    @Mapping(target = "updateUserId", source = "operatorId")
    void markSystemOperator(@MappingTarget AiMessage message, Long operatorId);

    /**
     * 构造流式内容版本更新实体。
     *
     * @param content        最新内容
     * @param contentVersion 新内容版本号
     * @return 仅含内容与内容版本号的局部更新实体
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "content", source = "content")
    @Mapping(target = "contentVersion", source = "contentVersion")
    AiMessage toStreamingContentPatch(String content, int contentVersion);

    /**
     * 构造流式消息终态更新实体。
     *
     * @param content        最终内容；null 表示不改内容
     * @param terminalStatus 终态状态
     * @return 仅含内容与状态的局部更新实体
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "content", source = "content")
    @Mapping(target = "status", source = "terminalStatus")
    AiMessage toMessageFinishPatch(String content, MessageStatus terminalStatus);

    /**
     * 构造待插入的上下文快照实体。
     *
     * @param sessionId              会话 ID
     * @param versionNo              快照版本号
     * @param coveredThroughMessageId 覆盖到的最后一条消息 ID
     * @param summaryContent         摘要正文
     * @param modelId                摘要模型 ID
     * @param modelName              摘要模型名称
     * @return 未持久化上下文快照实体
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "sessionId", source = "sessionId")
    @Mapping(target = "versionNo", source = "versionNo")
    @Mapping(target = "coveredThroughMessageId", source = "coveredThroughMessageId")
    @Mapping(target = "summaryContent", source = "summaryContent")
    @Mapping(target = "modelId", source = "modelId")
    @Mapping(target = "modelName", source = "modelName")
    AiContextSnapshot newContextSnapshot(Long sessionId, int versionNo, Long coveredThroughMessageId,
                                         String summaryContent, Long modelId, String modelName);

    /**
     * 构造待插入的模型调用用量事件实体。
     *
     * @param sessionId             会话 ID
     * @param userMessageId         触发调用的用户输入消息 ID
     * @param callNo                调用序号
     * @param usageType             调用用途
     * @param modelId               模型 ID
     * @param modelName             模型名称
     * @param promptTokenCount      prompt token 数
     * @param completionTokenCount  completion token 数
     * @param usageSource           用量来源
     * @return 未持久化用量事件实体
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "sessionId", source = "sessionId")
    @Mapping(target = "userMessageId", source = "userMessageId")
    @Mapping(target = "callNo", source = "callNo")
    @Mapping(target = "usageType", source = "usageType")
    @Mapping(target = "modelId", source = "modelId")
    @Mapping(target = "modelName", source = "modelName")
    @Mapping(target = "promptTokenCount", source = "promptTokenCount")
    @Mapping(target = "completionTokenCount", source = "completionTokenCount")
    @Mapping(target = "usageSource", source = "usageSource")
    AiModelUsageEvent newUsageEvent(Long sessionId, Long userMessageId, Integer callNo, ModelUsageType usageType,
                                    Long modelId, String modelName, long promptTokenCount,
                                    long completionTokenCount, TokenUsageSource usageSource);

    /**
     * 构造待插入的会话技能冻结实体；冻结写入由会话运行时按需触发，操作人固定记 0 以跳过自动填充。
     *
     * @param sessionId           会话 ID
     * @param skillId             技能 ID
     * @param versionId           冻结版本 ID
     * @param status              冻结状态
     * @param invalidReason       失效原因
     * @param descriptionSnapshot 冻结描述快照
     * @param invalidatedTime     失效时间
     * @return 未持久化冻结实体
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "sessionId", source = "sessionId")
    @Mapping(target = "skillId", source = "skillId")
    @Mapping(target = "versionId", source = "versionId")
    @Mapping(target = "status", source = "status")
    @Mapping(target = "invalidReason", source = "invalidReason")
    @Mapping(target = "descriptionSnapshot", source = "descriptionSnapshot")
    @Mapping(target = "invalidatedTime", source = "invalidatedTime")
    @Mapping(target = "createUserId", constant = "0L")
    @Mapping(target = "updateUserId", constant = "0L")
    AiSessionSkill newSessionSkill(Long sessionId, Long skillId, Long versionId, SessionSkillStatus status,
                                   SessionSkillInvalidReason invalidReason, String descriptionSnapshot,
                                   LocalDateTime invalidatedTime);

    /**
     * 构造技能渲染用的技能元数据实体。
     *
     * @param id          技能 ID
     * @param name        技能名称
     * @param description 技能描述
     * @return 仅含渲染所需字段的技能实体
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "id", source = "id")
    @Mapping(target = "name", source = "name")
    @Mapping(target = "description", source = "description")
    AiSkill toSkillEntity(Long id, String name, String description);

    /**
     * 构造技能渲染用的资源索引实体。
     *
     * @param skillId   技能 ID
     * @param versionId 版本 ID
     * @param file      版本资源文件摘要
     * @return 资源索引实体
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "id", constant = "0L")
    @Mapping(target = "skillId", source = "skillId")
    @Mapping(target = "versionId", source = "versionId")
    @Mapping(target = "path", source = "file.path")
    @Mapping(target = "size", source = "file.size", qualifiedByName = "zeroIfNullInteger")
    @Mapping(target = "sha256", source = "file.sha256")
    @Mapping(target = "deleted", constant = "0")
    AiSkillFile toSkillFileEntity(Long skillId, Long versionId, SkillVersionFileVO file);

    /**
     * 出参时间格式，null 原样返回 null（用于最近消息时间可空字段）。
     *
     * @param time 时间
     * @return 格式化文本或 null
     */
    @Named("formatNullableTime")
    default String formatNullableTime(LocalDateTime time) {
        return time == null ? null : TIME_FORMATTER.format(time);
    }

    @Named("nullToEmpty")
    default String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    @Named("zeroIfNullLong")
    default Long zeroIfNullLong(Long value) {
        return value == null ? 0L : value;
    }

    @Named("zeroIfNullInteger")
    default Integer zeroIfNullInteger(Integer value) {
        return value == null ? 0 : value;
    }

    @Named("sessionStatusCode")
    default String sessionStatusCode(SessionStatus status) {
        return status == null ? "" : status.code();
    }

    @Named("messageTypeCode")
    default String messageTypeCode(MessageType type) {
        return type == null ? "" : type.code();
    }

    @Named("messageStatusCode")
    default String messageStatusCode(MessageStatus status) {
        return status == null ? "" : status.code();
    }

    @Named("initSourceCode")
    default String initSourceCode(ProjectInitSource source) {
        return source == null ? "" : source.code();
    }

    @Named("initStatusCode")
    default String initStatusCode(ProjectInitStatus status) {
        return status == null ? "" : status.code();
    }

    /**
     * 消息出参使用的工具结果正文：仅工具结果按上限截断，null 归一化为空串。
     */
    default String messageContent(AiMessage message, int toolResultMaxBytes) {
        String content = message.getContent() == null ? "" : message.getContent();
        if (message.getMessageType() != MessageType.TOOL_RESULT) {
            return content;
        }
        return Utf8Truncation.truncate(content, toolResultMaxBytes).content();
    }

    /**
     * 判断工具结果正文是否会被截断。
     */
    default boolean isMessageTruncated(AiMessage message, int toolResultMaxBytes) {
        if (message.getMessageType() != MessageType.TOOL_RESULT) {
            return false;
        }
        String content = message.getContent() == null ? "" : message.getContent();
        return Utf8Truncation.truncate(content, toolResultMaxBytes).truncated();
    }

    /**
     * 平台通知消息输出通知子类型代码，非平台通知或占位值输出空串。
     */
    default String noticeType(AiMessage message) {
        return message.getMessageType() == MessageType.PLATFORM_NOTICE
                && message.getNoticeType() != null && message.getNoticeType() != PlatformNoticeType.NONE
                ? message.getNoticeType().code() : "";
    }

    /**
     * 非用户输入与平台通知消息输出智能体名称快照，其余输出空串。
     */
    default String agentName(AiMessage message) {
        if (message.getMessageType() == MessageType.PLATFORM_NOTICE
                || message.getMessageType() == MessageType.USER_INPUT) {
            return "";
        }
        return nullToEmpty(message.getAgentName());
    }

    /**
     * 非用户输入与平台通知消息输出模型名称快照，其余输出空串。
     */
    default String modelName(AiMessage message) {
        if (message.getMessageType() == MessageType.PLATFORM_NOTICE
                || message.getMessageType() == MessageType.USER_INPUT) {
            return "";
        }
        return nullToEmpty(message.getModelName());
    }
}
