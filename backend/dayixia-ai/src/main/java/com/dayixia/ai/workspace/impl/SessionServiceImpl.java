package com.dayixia.ai.workspace.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.dayixia.ai.channel.api.ChannelAccountCatalog;
import com.dayixia.ai.channel.api.model.ChannelAccountAvailability;
import com.dayixia.ai.workspace.api.SessionService;
import com.dayixia.ai.workspace.api.SessionSkillService;
import com.dayixia.ai.workspace.api.enums.MessageStatus;
import com.dayixia.ai.workspace.api.enums.MessageType;
import com.dayixia.ai.workspace.api.enums.ProjectInitStatus;
import com.dayixia.ai.workspace.api.enums.SessionStatus;
import com.dayixia.ai.workspace.api.model.SessionDeleteResult;
import com.dayixia.ai.workspace.api.model.SessionRef;
import com.dayixia.ai.workspace.api.model.SessionStateRef;
import com.dayixia.ai.workspace.api.model.SessionVO;
import com.dayixia.ai.workspace.config.ProjectProperties;
import com.dayixia.ai.workspace.converter.WorkspaceConverter;
import com.dayixia.ai.workspace.entity.AiMessage;
import com.dayixia.ai.workspace.entity.AiProject;
import com.dayixia.ai.workspace.entity.AiSession;
import com.dayixia.ai.workspace.entity.AiWorkspace;
import com.dayixia.ai.workspace.mapper.AiMessageMapper;
import com.dayixia.ai.workspace.mapper.AiProjectMapper;
import com.dayixia.ai.workspace.mapper.AiSessionMapper;
import com.dayixia.ai.workspace.mapper.AiWorkspaceMapper;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.common.tx.TransactionHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * 会话领域实现：列表、创建复用、改名、删除交接、清理校验与生成标志条件抢占。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SessionServiceImpl implements SessionService {

    private static final String DEFAULT_TITLE = "新会话";
    private static final String DEFAULT_CHANNEL_TYPE = "PLATFORM";
    private static final String DEFAULT_CHANNEL_KEY = "platform-default";
    private static final int MAX_CLAIM_TOKEN_LENGTH = 36;

    private final AiProjectMapper projectMapper;
    private final AiWorkspaceMapper workspaceMapper;
    private final AiSessionMapper sessionMapper;
    private final AiMessageMapper messageMapper;
    private final ChannelAccountCatalog channelAccountCatalog;
    private final ProjectProperties properties;
    private final WorkspaceConverter converter;
    private final TransactionHelper transactionHelper;
    private final ObjectProvider<SessionSkillService> sessionSkillServiceProvider;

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
        AiSession active = selectActive(projectId);
        if (active != null && countSessionMessages(active.getId()) == 0) {
            return converter.toSessionVO(active);
        }
        Long channelAccountId = resolveDefaultChannelAccountId();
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
        requireOwnedProject(ownerUserId, projectId);
        try {
            Long activeSessionId = transactionHelper.executeInTransaction(() -> {
                AiSession target = selectOwnedSession(sessionId, projectId);
                if (target == null) {
                    throw new BusinessException(ErrorCode.SESSION_NOT_FOUND);
                }
                boolean wasActive = target.getStatus() == SessionStatus.ACTIVE;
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
                Long channelAccountId = resolveReplacementChannel(target.getChannelAccountId());
                AiSession created = insertSession(projectId, channelAccountId);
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

    private AiProject requireOwnedProject(Long ownerUserId, Long projectId) {
        if (ownerUserId == null || ownerUserId <= 0) {
            throw new BusinessException(ErrorCode.NOT_LOGGED_IN);
        }
        AiProject project = projectId == null ? null : projectMapper.selectById(projectId);
        if (project == null) {
            throw new BusinessException(ErrorCode.PROJECT_NOT_FOUND);
        }
        AiWorkspace workspace = workspaceMapper.selectById(project.getWorkspaceId());
        if (workspace == null || !ownerUserId.equals(workspace.getOwnerUserId())) {
            throw new BusinessException(ErrorCode.PROJECT_NOT_FOUND);
        }
        return project;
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

    private Long resolveDefaultChannelAccountId() {
        ChannelAccountAvailability availability = channelAccountCatalog.checkAvailable(
                DEFAULT_CHANNEL_TYPE, DEFAULT_CHANNEL_KEY);
        if (availability == null) {
            throw new BusinessException(ErrorCode.CHANNEL_ACCOUNT_NOT_FOUND, DEFAULT_CHANNEL_KEY);
        }
        if (!availability.available()) {
            throw new BusinessException(ErrorCode.CHANNEL_ACCOUNT_NOT_AVAILABLE, DEFAULT_CHANNEL_KEY);
        }
        return availability.id();
    }

    private Long resolveReplacementChannel(Long previousChannelAccountId) {
        if (previousChannelAccountId != null && previousChannelAccountId > 0) {
            ChannelAccountAvailability previous = channelAccountCatalog.checkAvailable(previousChannelAccountId);
            if (previous != null && previous.available()) {
                return previous.id();
            }
        }
        return resolveDefaultChannelAccountId();
    }
}
