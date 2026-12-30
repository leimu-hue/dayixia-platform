package com.dayixia.ai.workspace.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.dayixia.ai.channel.api.ChannelAccountCatalog;
import com.dayixia.ai.runtime.config.ChatProperties;
import com.dayixia.ai.workspace.api.SessionService;
import com.dayixia.ai.workspace.api.SessionSkillService;
import com.dayixia.ai.workspace.api.enums.MessageStatus;
import com.dayixia.ai.workspace.api.enums.MessageType;
import com.dayixia.ai.workspace.api.enums.PlatformNoticeType;
import com.dayixia.ai.workspace.api.enums.ProjectInitStatus;
import com.dayixia.ai.workspace.api.enums.SessionSkillInvalidReason;
import com.dayixia.ai.workspace.api.enums.SessionStatus;
import com.dayixia.ai.workspace.api.model.*;
import com.dayixia.ai.workspace.config.ProjectProperties;
import com.dayixia.ai.workspace.converter.WorkspaceConverter;
import com.dayixia.ai.workspace.entity.AiMessage;
import com.dayixia.ai.workspace.entity.AiProject;
import com.dayixia.ai.workspace.entity.AiSession;
import com.dayixia.ai.workspace.mapper.AiMessageMapper;
import com.dayixia.ai.workspace.mapper.AiProjectMapper;
import com.dayixia.ai.workspace.mapper.AiSessionMapper;
import com.dayixia.ai.workspace.mapper.AiWorkspaceMapper;
import com.dayixia.ai.workspace.support.WorkspaceMessageWriter;
import com.dayixia.common.Constants;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.common.i18n.MessageHelper;
import com.dayixia.common.i18n.MessageKeys;
import com.dayixia.common.tx.TransactionHelper;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.DefaultSessionService;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.compaction.CompactionResult;
import org.springframework.ai.session.compaction.CompactionStrategy;
import org.springframework.ai.session.compaction.CompactionTrigger;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * 会话领域实现：同时承载业务会话服务与框架会话服务，统一会话管理、消息读写、事件仓储与压缩入口。
 */
@Slf4j
@Service
public class SessionServiceImpl implements SessionService, org.springframework.ai.session.SessionService {

    private static final String DEFAULT_TITLE = "新会话";
    private static final int MAX_CLAIM_TOKEN_LENGTH = 36;
    private static final int MAX_CLIENT_MESSAGE_ID_LENGTH = 64;
    private static final int MAX_ERROR_MESSAGE_LENGTH = 255;

    private final AiProjectMapper projectMapper;
    private final AiWorkspaceMapper workspaceMapper;
    private final AiSessionMapper sessionMapper;
    private final AiMessageMapper messageMapper;
    private final ChannelAccountCatalog channelAccountCatalog;
    private final ProjectProperties properties;
    private final WorkspaceConverter converter;
    private final TransactionHelper transactionHelper;
    private final ObjectProvider<SessionSkillService> sessionSkillServiceProvider;
    private final WorkspaceMessageWriter messageWriter;
    private final ChatProperties chatProperties;
    private final MessageHelper messageHelper;
    private final org.springframework.ai.session.SessionService frameworkSessionService;

    public SessionServiceImpl(AiProjectMapper projectMapper, AiWorkspaceMapper workspaceMapper,
                              AiSessionMapper sessionMapper, AiMessageMapper messageMapper,
                              ChannelAccountCatalog channelAccountCatalog, ProjectProperties properties,
                              WorkspaceConverter converter, TransactionHelper transactionHelper,
                              ObjectProvider<SessionSkillService> sessionSkillServiceProvider,
                              WorkspaceMessageWriter messageWriter, ChatProperties chatProperties,
                              MessageHelper messageHelper, AiMessageSessionRepository sessionRepository) {
        this.projectMapper = projectMapper;
        this.workspaceMapper = workspaceMapper;
        this.sessionMapper = sessionMapper;
        this.messageMapper = messageMapper;
        this.channelAccountCatalog = channelAccountCatalog;
        this.properties = properties;
        this.converter = converter;
        this.transactionHelper = transactionHelper;
        this.sessionSkillServiceProvider = sessionSkillServiceProvider;
        this.messageWriter = messageWriter;
        this.chatProperties = chatProperties;
        this.messageHelper = messageHelper;
        this.frameworkSessionService = DefaultSessionService.builder()
                .sessionRepository(sessionRepository)
                .allowSystemMessages(false)
                .defaultTimeToLive(Duration.ofDays(60))
                .build();
    }

    @Override
    public List<SessionVO> listByProject(Long ownerUserId, Long projectId) {
        requireOwnedProject(ownerUserId, projectId);
        int limit = properties.quota().maxSessionsPerProject();
        List<AiSession> sessions = sessionMapper.selectList(new LambdaQueryWrapper<AiSession>()
                .eq(AiSession::getProjectId, projectId)
                .last("ORDER BY CASE WHEN status = 'ACTIVE' THEN 0 ELSE 1 END, update_time DESC, id DESC LIMIT "
                        + limit));
        return sessions.stream().map(converter::toSessionVO).toList();
    }

    @Override
    public SessionVO createOrReuseActive(Long ownerUserId, Long projectId) {
        AiProject project = requireOwnedProject(ownerUserId, projectId);
        if (project.getInitStatus() == ProjectInitStatus.IMPORTING) {
            throw new BusinessException(ErrorCode.PROJECT_IMPORTING);
        }
        if (project.getInitStatus() == ProjectInitStatus.FAILED) {
            throw new BusinessException(ErrorCode.PROJECT_INIT_FAILED);
        }
        Long channelAccountId = requireAvailableProjectChannel(project);
        AiSession active = selectActive(projectId);
        if (active != null && countSessionMessages(active.getId()) == 0) {
            return converter.toSessionVO(active);
        }
        try {
            return transactionHelper.executeInTransaction(() -> {
                AiSession current = selectActive(projectId);
                if (current != null && countSessionMessages(current.getId()) == 0) {
                    return converter.toSessionVO(current);
                }
                long sessionCount = sessionMapper.selectCount(new LambdaQueryWrapper<AiSession>()
                        .eq(AiSession::getProjectId, projectId));
                if (sessionCount >= properties.quota().maxSessionsPerProject()) {
                    throw new BusinessException(ErrorCode.SESSION_QUOTA_EXCEEDED);
                }
                if (current != null) {
                    sessionMapper.updateById(converter.toSessionStatusPatch(current.getId(), SessionStatus.HISTORY));
                }
                AiSession created = insertSession(projectId, channelAccountId);
                return converter.toSessionVO(created);
            });
        } catch (DuplicateKeyException e) {
            AiSession concurrent = selectActive(projectId);
            if (concurrent != null) {
                return converter.toSessionVO(concurrent);
            }
            throw new BusinessException(ErrorCode.DATA_CONFLICT, e);
        }
    }

    @Override
    public SessionVO rename(Long ownerUserId, Long projectId, Long sessionId, String title) {
        requireOwnedProject(ownerUserId, projectId);
        String normalized = title == null ? "" : title.trim();
        int length = normalized.codePointCount(0, normalized.length());
        if (length < 1 || length > 100) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "title");
        }
        AiSession session = selectOwnedSession(sessionId, projectId);
        if (session == null) {
            throw new BusinessException(ErrorCode.SESSION_NOT_FOUND);
        }
        AiSession patch = converter.toSessionRenamePatch(session.getId(), normalized);
        if (sessionMapper.updateById(patch) == 0) {
            throw new BusinessException(ErrorCode.SESSION_NOT_FOUND);
        }
        AiSession refreshed = sessionMapper.selectById(session.getId());
        return converter.toSessionVO(refreshed == null ? session : refreshed);
    }

    @Override
    public SessionDeleteResult deleteAndEnsureActive(Long ownerUserId, Long projectId, Long sessionId) {
        AiProject project = requireOwnedProject(ownerUserId, projectId);
        try {
            Long activeSessionId = transactionHelper.executeInTransaction(() -> {
                AiSession target = selectOwnedSession(sessionId, projectId);
                if (target == null) {
                    throw new BusinessException(ErrorCode.SESSION_NOT_FOUND);
                }
                boolean wasActive = target.getStatus() == SessionStatus.ACTIVE;
                Long projectChannelId = null;
                if (wasActive) {
                    projectChannelId = requireAvailableProjectChannel(project);
                }
                sessionMapper.deleteById(target.getId());
                sessionSkillServiceProvider.getObject().removeForSessions(List.of(target.getId()));
                if (!wasActive) {
                    AiSession current = selectActive(projectId);
                    if (current != null) {
                        return current.getId();
                    }
                }
                long remaining = sessionMapper.selectCount(new LambdaQueryWrapper<AiSession>()
                        .eq(AiSession::getProjectId, projectId));
                if (remaining >= properties.quota().maxSessionsPerProject()) {
                    throw new BusinessException(ErrorCode.SESSION_QUOTA_EXCEEDED);
                }
                if (projectChannelId == null) {
                    projectChannelId = requireAvailableProjectChannel(project);
                }
                AiSession created = insertSession(projectId, projectChannelId);
                return created.getId();
            });
            return new SessionDeleteResult(activeSessionId);
        } catch (DuplicateKeyException e) {
            AiSession concurrent = selectActive(projectId);
            if (concurrent != null) {
                return new SessionDeleteResult(concurrent.getId());
            }
            throw new BusinessException(ErrorCode.DATA_CONFLICT, e);
        }
    }

    @Override
    public SessionRef requireActive(Long ownerUserId, Long projectId, Long sessionId) {
        requireOwnedProject(ownerUserId, projectId);
        AiSession session = selectOwnedSession(sessionId, projectId);
        if (session == null) {
            throw new BusinessException(ErrorCode.SESSION_NOT_FOUND);
        }
        if (session.getStatus() != SessionStatus.ACTIVE) {
            throw new BusinessException(ErrorCode.SESSION_NOT_ACTIVE);
        }
        return converter.toSessionRef(session, projectId);
    }

    @Override
    public void requireOwnedSession(Long ownerUserId, Long projectId, Long sessionId) {
        requireOwnedProject(ownerUserId, projectId);
        if (selectOwnedSession(sessionId, projectId) == null) {
            throw new BusinessException(ErrorCode.SESSION_NOT_FOUND);
        }
    }

    @Override
    public boolean tryAcquireGenerating(Long sessionId, String token, LocalDateTime now, Duration staleAfter) {
        if (sessionId == null || now == null || staleAfter == null
                || StringUtils.isBlank(token) || token.length() > MAX_CLAIM_TOKEN_LENGTH) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "generating");
        }
        LocalDateTime normalizedNow = now.truncatedTo(ChronoUnit.SECONDS);
        AiSession patch = converter.toSessionGeneratingPatch(true, token, normalizedNow);
        int acquired = sessionMapper.update(patch, new LambdaUpdateWrapper<AiSession>()
                .eq(AiSession::getId, sessionId)
                .eq(AiSession::getDeleted, 0)
                .eq(AiSession::getStatus, SessionStatus.ACTIVE)
                .eq(AiSession::getGenerating, false));
        if (acquired == 1) {
            return true;
        }
        AiSession current = sessionMapper.selectById(sessionId);
        if (current == null || current.getStatus() != SessionStatus.ACTIVE
                || !Boolean.TRUE.equals(current.getGenerating())
                || current.getGeneratingSince() == null) {
            return false;
        }
        LocalDateTime cutoff = normalizedNow.minus(staleAfter);
        if (!current.getGeneratingSince().isBefore(cutoff)) {
            return false;
        }
        AiSession reclaimPatch = converter.toSessionGeneratingPatch(null, token, normalizedNow);
        int reclaimed = sessionMapper.update(reclaimPatch, new LambdaUpdateWrapper<AiSession>()
                .eq(AiSession::getId, sessionId)
                .eq(AiSession::getDeleted, 0)
                .eq(AiSession::getStatus, SessionStatus.ACTIVE)
                .eq(AiSession::getGenerating, true)
                .lt(AiSession::getGeneratingSince, cutoff));
        if (reclaimed == 1) {
            AiMessage streamingPatch = converter.toMessageStatusPatch(MessageStatus.FAILED);
            messageMapper.update(streamingPatch, new LambdaUpdateWrapper<AiMessage>()
                    .eq(AiMessage::getSessionId, sessionId)
                    .eq(AiMessage::getMessageType, MessageType.MODEL_OUTPUT)
                    .eq(AiMessage::getStatus, MessageStatus.STREAMING));
            return true;
        }
        return false;
    }

    @Override
    public void releaseGenerating(Long sessionId, String token) {
        if (sessionId == null || StringUtils.isBlank(token) || token.length() > MAX_CLAIM_TOKEN_LENGTH) {
            log.warn("Skip releasing generating flag with missing parameters sessionId={}", sessionId);
            return;
        }
        AiSession patch = converter.toSessionGeneratingPatch(false, "", null);
        int updated = sessionMapper.update(patch, new LambdaUpdateWrapper<AiSession>()
                .eq(AiSession::getId, sessionId)
                .eq(AiSession::getDeleted, 0)
                .eq(AiSession::getGenerating, true)
                .eq(AiSession::getGeneratingToken, token));
        if (updated == 0) {
            log.warn("Session generating flag already released or reclaimed sessionId={}", sessionId);
        }
    }

    @Override
    public Map<Long, SessionStateRef> findStates(Collection<Long> sessionIds) {
        if (sessionIds == null || sessionIds.isEmpty()) {
            return Map.of();
        }
        Set<Long> distinct = new LinkedHashSet<>();
        for (Long id : sessionIds) {
            if (id != null) {
                distinct.add(id);
            }
        }
        if (distinct.isEmpty()) {
            return Map.of();
        }
        List<AiSession> sessions = sessionMapper.selectList(new LambdaQueryWrapper<AiSession>()
                .select(AiSession::getId, AiSession::getStatus)
                .in(AiSession::getId, distinct));
        Map<Long, SessionStateRef> result = new LinkedHashMap<>();
        for (AiSession session : sessions) {
            result.put(session.getId(), converter.toSessionStateRef(session));
        }
        return result;
    }

    @Override
    public UserAppendResult appendUser(Long sessionId, Long userId, String content, String clientMessageId) {
        String normalized = content == null ? "" : content.trim();
        if (normalized.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "content");
        }
        if (normalized.getBytes(StandardCharsets.UTF_8).length > chatProperties.maxContentBytes()) {
            throw new BusinessException(ErrorCode.MSG_CONTENT_TOO_LONG);
        }
        String key;
        if (clientMessageId == null || clientMessageId.isBlank()) {
            key = UUID.randomUUID().toString();
        } else {
            if (clientMessageId.length() > MAX_CLIENT_MESSAGE_ID_LENGTH) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "clientMessageId");
            }
            key = clientMessageId;
        }
        AiSession session = sessionId == null ? null : sessionMapper.selectById(sessionId);
        if (session == null) {
            throw new BusinessException(ErrorCode.SESSION_NOT_FOUND);
        }
        String messageKey = key;
        try {
            return transactionHelper.executeInTransaction(() -> {
                AiMessage message = converter.newMessage(sessionId, MessageType.USER_INPUT);
                converter.applyUserInput(message, normalized, messageKey);
                messageMapper.insert(message);
                LocalDateTime time = message.getCreateTime() == null ? LocalDateTime.now() : message.getCreateTime();
                String newTitle = DEFAULT_TITLE.equals(session.getTitle())
                        ? truncateCodePoints(normalized, chatProperties.titleMaxCodePoints()) : null;
                sessionMapper.updateById(converter.toSessionLastMessageAndTitlePatch(sessionId, time, newTitle));
                sessionMapper.increaseEventVersion(sessionId);
                return new UserAppendResult(message, false);
            });
        } catch (DuplicateKeyException e) {
            AiMessage existing = findUserMessage(sessionId, key);
            if (existing != null) {
                return new UserAppendResult(existing, true);
            }
            throw e;
        }
    }

    @Override
    public void appendPlatformNotice(Long sessionId, Long userId, String noticeType, String noticeData,
                                     String content, MessageStatus status, int errorCode, String errorMessage) {
        AiSession session = sessionId == null ? null : sessionMapper.selectById(sessionId);
        if (session == null) {
            throw new BusinessException(ErrorCode.SESSION_NOT_FOUND);
        }
        PlatformNoticeType parsedType = PlatformNoticeType.ofCode(noticeType);
        if (parsedType == null || parsedType == PlatformNoticeType.NONE) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "noticeType");
        }
        AiMessage message = converter.newMessage(sessionId, MessageType.PLATFORM_NOTICE);
        converter.applyPlatformNotice(message, parsedType,
                noticeData == null || noticeData.isBlank() ? "{}" : noticeData,
                content == null ? "" : content,
                status == null ? MessageStatus.SUCCESS : status,
                errorCode,
                truncateChars(errorMessage, MAX_ERROR_MESSAGE_LENGTH));
        messageMapper.insert(message);
        LocalDateTime time = message.getCreateTime() == null ? LocalDateTime.now() : message.getCreateTime();
        sessionMapper.updateById(converter.toSessionLastMessagePatch(sessionId, time));
    }

    @Override
    @Transactional
    public void appendSkillInvalidationNotices(List<SkillInvalidationNotice> notices) {
        if (notices == null || notices.isEmpty()) {
            return;
        }
        for (SkillInvalidationNotice notice : notices) {
            if (notice == null) {
                continue;
            }
            AiSession session = notice.sessionId() == null ? null : sessionMapper.selectById(notice.sessionId());
            if (session == null) {
                log.warn("Skip skill invalidation notice for missing or deleted session sessionId={}",
                        notice.sessionId());
                continue;
            }
            String reason = notice.reason() == null ? "" : notice.reason();
            int revision = notice.revision() == null ? 0 : notice.revision();
            String skillName = notice.skillName() == null ? "" : notice.skillName();
            String message = invalidationMessage(reason, skillName, revision, notice.versionId());
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("skillId", notice.skillId() == null ? 0L : notice.skillId());
            data.put("skillName", skillName);
            data.put("versionId", notice.versionId() == null ? 0L : notice.versionId());
            data.put("revision", revision);
            data.put("reason", reason);
            data.put("message", message);
            String noticeData = messageWriter.writeJson(data);
            AiMessage row = converter.newMessage(notice.sessionId(), MessageType.PLATFORM_NOTICE);
            converter.applyPlatformNotice(row, PlatformNoticeType.SKILL_INVALIDATED, noticeData, message,
                    MessageStatus.SUCCESS, 0, "");
            // 技能失效通知由领域事件触发的系统动作写入，审计操作人固定记 0，刻意指定非空值跳过自动填充
            converter.markSystemOperator(row, 0L);
            messageMapper.insert(row);
            LocalDateTime time = row.getCreateTime() == null ? LocalDateTime.now() : row.getCreateTime();
            sessionMapper.updateById(converter.toSessionLastMessagePatch(notice.sessionId(), time));
        }
    }

    @Override
    @Transactional(readOnly = true)
    public MessagePage listBySession(Long sessionId, Long beforeId, int size, int toolResultMaxBytes) {
        if (beforeId != null && beforeId <= 0) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "beforeId");
        }
        if (size <= 0) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "size");
        }
        int pageSize = Math.min(size, Constants.MAX_PAGE_SIZE);
        LambdaQueryWrapper<AiMessage> wrapper = new LambdaQueryWrapper<AiMessage>()
                .eq(AiMessage::getSessionId, sessionId);
        if (beforeId != null) {
            wrapper.lt(AiMessage::getId, beforeId);
        }
        wrapper.orderByDesc(AiMessage::getId).last("LIMIT " + (pageSize + 1));
        List<AiMessage> rows = new ArrayList<>(messageMapper.selectList(wrapper));
        boolean hasMore = rows.size() > pageSize;
        if (hasMore) {
            rows.removeLast();
        }
        Collections.reverse(rows);
        int maxToolBytes = toolResultMaxBytes <= 0 ? chatProperties.toolResultMaxBytes() : toolResultMaxBytes;
        List<MessageVO> list = rows.stream().map(row -> converter.toMessageVO(row, maxToolBytes)).toList();
        Long nextBeforeId = hasMore && !list.isEmpty() ? list.getFirst().id() : null;
        return new MessagePage(list, hasMore, nextBeforeId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MessageVO> replayByIdempotencyKey(Long sessionId, String clientMessageId,
                                                  int toolResultMaxBytes) {
        if (sessionId == null || clientMessageId == null || clientMessageId.isBlank()) {
            return List.of();
        }
        AiMessage userMessage = findUserMessage(sessionId, clientMessageId);
        if (userMessage == null) {
            return List.of();
        }
        List<AiMessage> rows = messageMapper.selectList(new LambdaQueryWrapper<AiMessage>()
                .eq(AiMessage::getSessionId, sessionId)
                .ge(AiMessage::getId, userMessage.getId())
                .orderByAsc(AiMessage::getId));
        int maxToolBytes = toolResultMaxBytes <= 0 ? chatProperties.toolResultMaxBytes() : toolResultMaxBytes;
        List<MessageVO> result = new ArrayList<>();
        for (AiMessage row : rows) {
            if (!Objects.equals(row.getId(), userMessage.getId()) && row.getMessageType() == MessageType.USER_INPUT) {
                break;
            }
            result.add(converter.toMessageVO(row, maxToolBytes));
        }
        return List.copyOf(result);
    }

    @Override
    @Transactional
    public void touchLastMessageAt(Long sessionId, LocalDateTime messageTime) {
        if (sessionId == null) {
            return;
        }
        AiSession session = sessionMapper.selectById(sessionId);
        if (session == null) {
            return;
        }
        LocalDateTime time = messageTime == null ? LocalDateTime.now() : messageTime;
        sessionMapper.updateById(converter.toSessionLastMessagePatch(sessionId, time));
    }

    @Override
    public Session create(CreateSessionRequest request) {
        return frameworkSessionService.create(request);
    }

    @Override
    public Session findOrCreate(CreateSessionRequest request) {
        return frameworkSessionService.findOrCreate(request);
    }

    @Override
    public Session findById(String sessionId) {
        return frameworkSessionService.findById(sessionId);
    }

    @Override
    public List<Session> findByMetadata(String name, String value) {
        return frameworkSessionService.findByMetadata(name, value);
    }

    @Override
    public void delete(String sessionId) {
        frameworkSessionService.delete(sessionId);
    }

    @Override
    public int deleteExpiredSessions(java.time.Instant before) {
        return frameworkSessionService.deleteExpiredSessions(before);
    }

    @Override
    public void appendEvent(SessionEvent event) {
        frameworkSessionService.appendEvent(event);
    }

    @Override
    public boolean appendEvents(String sessionId, List<SessionEvent> events, long expectedVersion) {
        return frameworkSessionService.appendEvents(sessionId, events, expectedVersion);
    }

    @Override
    public long getEventVersion(String sessionId) {
        return frameworkSessionService.getEventVersion(sessionId);
    }

    @Override
    public List<SessionEvent> getEvents(String sessionId, EventFilter filter) {
        return frameworkSessionService.getEvents(sessionId, filter);
    }

    @Override
    public List<SessionEvent> searchEvents(String sessionId, org.springframework.ai.session.EventQuery query) {
        return frameworkSessionService.searchEvents(sessionId, query);
    }

    @Override
    public CompactionResult compact(String sessionId, CompactionTrigger trigger, CompactionStrategy strategy) {
        return frameworkSessionService.compact(sessionId, trigger, strategy);
    }

    private AiProject requireOwnedProject(Long ownerUserId, Long projectId) {
        return ProjectOwnershipGuard.requireOwned(ownerUserId, projectId, projectMapper, workspaceMapper, true);
    }

    private AiSession selectActive(Long projectId) {
        return sessionMapper.selectOne(new LambdaQueryWrapper<AiSession>()
                .eq(AiSession::getProjectId, projectId)
                .eq(AiSession::getStatus, SessionStatus.ACTIVE)
                .last("LIMIT 1"));
    }

    private AiSession selectOwnedSession(Long sessionId, Long projectId) {
        if (sessionId == null) {
            return null;
        }
        return sessionMapper.selectOne(new LambdaQueryWrapper<AiSession>()
                .eq(AiSession::getId, sessionId)
                .eq(AiSession::getProjectId, projectId)
                .last("LIMIT 1"));
    }

    private long countSessionMessages(Long sessionId) {
        return messageMapper.selectCount(new LambdaQueryWrapper<AiMessage>()
                .eq(AiMessage::getSessionId, sessionId));
    }

    private AiSession insertSession(Long projectId, Long channelAccountId) {
        AiSession session = converter.newSession(projectId, DEFAULT_TITLE, channelAccountId, LocalDateTime.now());
        sessionMapper.insert(session);
        return session;
    }

    private Long requireAvailableProjectChannel(AiProject project) {
        Long channelAccountId = project.getChannelAccountId();
        return ChannelAccountCatalog.requireAvailable(channelAccountCatalog, channelAccountId).id();
    }

    private AiMessage findUserMessage(Long sessionId, String clientMessageId) {
        return messageMapper.selectOne(new LambdaQueryWrapper<AiMessage>()
                .eq(AiMessage::getSessionId, sessionId)
                .eq(AiMessage::getClientMessageId, clientMessageId)
                .eq(AiMessage::getMessageType, MessageType.USER_INPUT)
                .orderByAsc(AiMessage::getId)
                .last("LIMIT 1"));
    }

    private String invalidationMessage(String reason, String skillName, int revision, Long versionId) {
        SessionSkillInvalidReason parsed = SessionSkillInvalidReason.ofCode(reason);
        String key = parsed == null || parsed.messageKey() == null
                ? MessageKeys.SKILL_INVALIDATED_AGENT_UNMOUNTED
                : parsed.messageKey();
        Object version = revision > 0 ? revision : (versionId == null ? 0 : versionId);
        return messageHelper.get(key, skillName, version);
    }

    private static String truncateCodePoints(String value, int maxCodePoints) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        if (value.codePointCount(0, value.length()) <= maxCodePoints) {
            return value;
        }
        int end = value.offsetByCodePoints(0, maxCodePoints);
        return value.substring(0, end);
    }

    private static String truncateChars(String value, int maxChars) {
        if (value == null) {
            return "";
        }
        if (value.length() <= maxChars) {
            return value;
        }
        return value.substring(0, maxChars);
    }
}
