package com.dayixia.ai.workspace.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.dayixia.ai.skill.api.SkillPinQuery;
import com.dayixia.ai.skill.api.SkillVersionQuery;
import com.dayixia.ai.skill.api.model.SkillRuntimeSnapshot;
import com.dayixia.ai.skill.api.model.SkillVersionIdentity;
import com.dayixia.ai.workspace.api.SessionSkillService;
import com.dayixia.ai.workspace.api.SessionStateQuery;
import com.dayixia.ai.workspace.api.enums.SessionSkillInvalidReason;
import com.dayixia.ai.workspace.api.enums.SessionSkillStatus;
import com.dayixia.ai.workspace.api.enums.SessionStatus;
import com.dayixia.ai.workspace.api.event.SkillInvalidatedEvent;
import com.dayixia.ai.workspace.api.model.SessionStateRef;
import com.dayixia.ai.workspace.converter.WorkspaceConverter;
import com.dayixia.ai.workspace.entity.AiSessionSkill;
import com.dayixia.ai.workspace.mapper.AiSessionSkillMapper;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.common.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Lazy;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Pattern;

/**
 * 会话技能冻结实现：按需冻结、发送前核对、失效事件发布与版本保护查询。
 */
@Slf4j
@Service
public class SessionSkillPinServiceImpl implements SessionSkillService, SkillPinQuery {

    private static final Pattern NAME_PATTERN = Pattern.compile("^[a-z0-9]+(?:-[a-z0-9]+)*$");
    private static final String PUBLISHED = "PUBLISHED";
    private static final int DESCRIPTION_MAX_LENGTH = 1024;

    private final AiSessionSkillMapper sessionSkillMapper;
    private final SessionStateQuery sessionStateQuery;
    private final SkillVersionQuery versionQuery;
    private final ApplicationEventPublisher eventPublisher;
    private final WorkspaceConverter converter;

    /**
     * 构造会话技能冻结服务。
     *
     * @param sessionSkillMapper 会话技能冻结 Mapper
     * @param sessionStateQuery  会话状态批量查询契约
     * @param versionQuery       技能版本只读查询契约
     * @param eventPublisher     领域事件发布器
     * @param converter          工作区实体与投影转换器
     */
    public SessionSkillPinServiceImpl(AiSessionSkillMapper sessionSkillMapper,
                                      SessionStateQuery sessionStateQuery,
                                      @Lazy SkillVersionQuery versionQuery,
                                      ApplicationEventPublisher eventPublisher,
                                      WorkspaceConverter converter) {
        this.sessionSkillMapper = sessionSkillMapper;
        this.sessionStateQuery = sessionStateQuery;
        this.versionQuery = versionQuery;
        this.eventPublisher = eventPublisher;
        this.converter = converter;
    }

    @Override
    @Transactional
    public Long resolveVersion(Long sessionId, String skillName, Collection<String> mountedSkillNames) {
        if (sessionId == null || sessionId <= 0) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "sessionId");
        }
        String name = skillName == null ? "" : skillName;
        if (!NAME_PATTERN.matcher(name).matches()) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, name);
        }
        if (mountedSkillNames != null && !mountedSkillNames.contains(name)) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, name);
        }
        SkillRuntimeSnapshot snapshot = versionQuery.findSkillRawByName(name);
        if (snapshot == null || snapshot.deleted()) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, name);
        }
        if (snapshot.status() != EnabledStatus.ENABLED) {
            throw new BusinessException(ErrorCode.SKILL_NOT_AVAILABLE, name);
        }
        Long skillId = snapshot.id();
        AiSessionSkill existing = findPin(sessionId, skillId);
        if (existing != null && existing.getStatus() == SessionSkillStatus.ACTIVE) {
            SkillVersionIdentity version = versionQuery.findVersionRevision(existing.getVersionId());
            if (isPublishedAvailable(version)) {
                return existing.getVersionId();
            }
        }
        SkillRuntimeSnapshot locked = versionQuery.lockCurrentPublishedForFreeze(skillId);
        if (locked == null || locked.deleted()) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, name);
        }
        if (locked.status() != EnabledStatus.ENABLED) {
            throw new BusinessException(ErrorCode.SKILL_NOT_AVAILABLE, name);
        }
        Long versionId = locked.currentVersionId();
        if (versionId == null || versionId <= 0) {
            log.error("Skill has no current published version skillId={}", skillId);
            throw new BusinessException(ErrorCode.SKILL_NOT_AVAILABLE, name);
        }
        SkillVersionIdentity identity = versionQuery.findVersionRevision(versionId);
        if (!isPublishedAvailable(identity)) {
            log.error("Skill current published version is missing or unpublished skillId={} versionId={}",
                    skillId, versionId);
            throw new BusinessException(ErrorCode.SKILL_NOT_AVAILABLE, name);
        }
        String descriptionSnapshot = truncateChars(locked.description() == null ? "" : locked.description(),
                DESCRIPTION_MAX_LENGTH);
        LocalDateTime now = LocalDateTime.now();
        if (existing == null) {
            AiSessionSkill row = converter.newSessionSkill(sessionId, skillId, versionId,
                    SessionSkillStatus.ACTIVE, SessionSkillInvalidReason.NONE, descriptionSnapshot, now);
            try {
                sessionSkillMapper.insert(row);
                return versionId;
            } catch (DuplicateKeyException e) {
                AiSessionSkill concurrent = findPin(sessionId, skillId);
                if (concurrent == null) {
                    throw new BusinessException(ErrorCode.DATA_CONFLICT, e);
                }
                sessionSkillMapper.refreshFreeze(concurrent.getId(), versionId,
                        SessionSkillStatus.ACTIVE.code(), SessionSkillInvalidReason.NONE.code(),
                        descriptionSnapshot, now, now);
                return versionId;
            }
        }
        sessionSkillMapper.refreshFreeze(existing.getId(), versionId, SessionSkillStatus.ACTIVE.code(),
                SessionSkillInvalidReason.NONE.code(), descriptionSnapshot, now, now);
        return versionId;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, String> pinnedDescriptions(Long sessionId, Collection<Long> skillIds) {
        if (sessionId == null || sessionId <= 0 || skillIds == null || skillIds.isEmpty()) {
            return Map.of();
        }
        List<Long> distinct = distinctIds(skillIds);
        if (distinct.isEmpty()) {
            return Map.of();
        }
        List<AiSessionSkill> pins = sessionSkillMapper.selectList(new LambdaQueryWrapper<AiSessionSkill>()
                .eq(AiSessionSkill::getSessionId, sessionId)
                .in(AiSessionSkill::getSkillId, distinct)
                .eq(AiSessionSkill::getStatus, SessionSkillStatus.ACTIVE));
        Map<Long, String> result = new LinkedHashMap<>();
        for (AiSessionSkill pin : pins) {
            SkillVersionIdentity identity = versionQuery.findVersionRevision(pin.getVersionId());
            if (identity == null || identity.deleted()) {
                continue;
            }
            result.put(pin.getSkillId(), pin.getDescriptionSnapshot() == null ? "" : pin.getDescriptionSnapshot());
        }
        return result;
    }

    @Override
    @Transactional
    public void reconcile(Long sessionId, Collection<String> mountedSkillNames) {
        if (sessionId == null || sessionId <= 0) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "sessionId");
        }
        List<AiSessionSkill> pins = sessionSkillMapper.selectList(new LambdaQueryWrapper<AiSessionSkill>()
                .eq(AiSessionSkill::getSessionId, sessionId)
                .eq(AiSessionSkill::getStatus, SessionSkillStatus.ACTIVE));
        if (pins.isEmpty()) {
            return;
        }
        Set<String> mounted = mountedSkillNames == null ? Set.of() : new HashSet<>(mountedSkillNames);
        LocalDateTime now = LocalDateTime.now();
        for (AiSessionSkill pin : pins) {
            SkillRuntimeSnapshot skill = versionQuery.findSkillRaw(pin.getSkillId());
            SkillVersionIdentity version = versionQuery.findVersionRevision(pin.getVersionId());
            SessionSkillInvalidReason reason;
            if (skill == null || skill.deleted()) {
                reason = SessionSkillInvalidReason.SKILL_DELETED;
            } else if (skill.status() != EnabledStatus.ENABLED) {
                reason = SessionSkillInvalidReason.SKILL_DISABLED;
            } else if (skill.name() == null || !mounted.contains(skill.name())) {
                reason = SessionSkillInvalidReason.AGENT_UNMOUNTED;
            } else if (version == null || version.deleted()) {
                reason = SessionSkillInvalidReason.VERSION_EXPIRED;
            } else {
                continue;
            }
            int updated = sessionSkillMapper.invalidateIfActive(pin.getId(),
                    SessionSkillStatus.INVALIDATED.code(), reason.code(), now);
            if (updated == 1) {
                String skillName = skill == null || skill.name() == null ? "" : skill.name();
                int revision = version == null || version.revision() == null ? 0 : version.revision();
                eventPublisher.publishEvent(new SkillInvalidatedEvent(pin.getSessionId(), pin.getSkillId(),
                        skillName, pin.getVersionId(), revision, reason.code()));
            }
        }
    }

    @Override
    @Transactional
    public void invalidateBySkill(Long skillId, String skillName, String reason) {
        if (skillId == null || skillId <= 0) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "skillId");
        }
        SessionSkillInvalidReason invalidReason = SessionSkillInvalidReason.ofCode(reason);
        if (invalidReason == null || invalidReason == SessionSkillInvalidReason.NONE) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "reason");
        }
        List<AiSessionSkill> pins = sessionSkillMapper.selectList(new LambdaQueryWrapper<AiSessionSkill>()
                .eq(AiSessionSkill::getSkillId, skillId)
                .eq(AiSessionSkill::getStatus, SessionSkillStatus.ACTIVE));
        if (pins.isEmpty()) {
            return;
        }
        List<Long> sessionIds = pins.stream().map(AiSessionSkill::getSessionId).filter(Objects::nonNull)
                .distinct().toList();
        Map<Long, SessionStateRef> states = sessionStateQuery.findStates(sessionIds);
        String eventSkillName = skillName == null ? "" : skillName;
        LocalDateTime now = LocalDateTime.now();
        for (AiSessionSkill pin : pins) {
            SessionStateRef state = states.get(pin.getSessionId());
            if (state == null) {
                continue;
            }
            int updated = sessionSkillMapper.invalidateIfActive(pin.getId(),
                    SessionSkillStatus.INVALIDATED.code(), invalidReason.code(), now);
            if (updated == 1 && state.status() == SessionStatus.ACTIVE) {
                SkillVersionIdentity version = versionQuery.findVersionRevision(pin.getVersionId());
                int revision = version == null || version.revision() == null ? 0 : version.revision();
                eventPublisher.publishEvent(new SkillInvalidatedEvent(pin.getSessionId(), pin.getSkillId(),
                        eventSkillName, pin.getVersionId(), revision, invalidReason.code()));
            }
        }
    }

    @Override
    @Transactional
    public void removeForSessions(Collection<Long> sessionIds) {
        if (sessionIds == null || sessionIds.isEmpty()) {
            return;
        }
        List<Long> distinct = distinctPositiveIds(sessionIds);
        if (distinct.isEmpty()) {
            return;
        }
        sessionSkillMapper.delete(new LambdaQueryWrapper<AiSessionSkill>()
                .in(AiSessionSkill::getSessionId, distinct));
    }

    @Override
    @Transactional
    public void invalidateExpiredVersions(Long skillId, Collection<Long> versionIds) {
        if (skillId == null || versionIds == null || versionIds.isEmpty()) {
            return;
        }
        List<Long> distinctVersions = distinctIds(versionIds);
        if (distinctVersions.isEmpty()) {
            return;
        }
        List<AiSessionSkill> pins = sessionSkillMapper.selectList(new LambdaQueryWrapper<AiSessionSkill>()
                .eq(AiSessionSkill::getSkillId, skillId)
                .in(AiSessionSkill::getVersionId, distinctVersions)
                .eq(AiSessionSkill::getStatus, SessionSkillStatus.ACTIVE));
        if (pins.isEmpty()) {
            return;
        }
        List<Long> sessionIds = pins.stream().map(AiSessionSkill::getSessionId).filter(Objects::nonNull)
                .distinct().toList();
        Map<Long, SessionStateRef> states = sessionStateQuery.findStates(sessionIds);
        LocalDateTime now = LocalDateTime.now();
        for (AiSessionSkill pin : pins) {
            SessionStateRef state = states.get(pin.getSessionId());
            if (state == null || state.status() != SessionStatus.HISTORY) {
                continue;
            }
            sessionSkillMapper.invalidateIfActive(pin.getId(), SessionSkillStatus.INVALIDATED.code(),
                    SessionSkillInvalidReason.VERSION_EXPIRED.code(), now);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Set<Long> findActivePinnedVersionIds(Collection<Long> versionIds) {
        if (versionIds == null || versionIds.isEmpty()) {
            return Set.of();
        }
        List<Long> distinct = distinctIds(versionIds);
        if (distinct.isEmpty()) {
            return Set.of();
        }
        List<AiSessionSkill> pins = sessionSkillMapper.selectList(new LambdaQueryWrapper<AiSessionSkill>()
                .eq(AiSessionSkill::getStatus, SessionSkillStatus.ACTIVE)
                .in(AiSessionSkill::getVersionId, distinct));
        if (pins.isEmpty()) {
            return Set.of();
        }
        Map<Long, SessionStateRef> states = sessionStateQuery.findStates(
                pins.stream().map(AiSessionSkill::getSessionId).filter(Objects::nonNull).distinct().toList());
        Set<Long> result = new LinkedHashSet<>();
        for (AiSessionSkill pin : pins) {
            SessionStateRef state = states.get(pin.getSessionId());
            if (state != null && state.status() == SessionStatus.ACTIVE) {
                result.add(pin.getVersionId());
            }
        }
        return Set.copyOf(result);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, Long> countActivePinnedSessionsByVersions(Collection<Long> versionIds) {
        if (versionIds == null || versionIds.isEmpty()) {
            return Map.of();
        }
        List<Long> distinct = distinctIds(versionIds);
        if (distinct.isEmpty()) {
            return Map.of();
        }
        Map<Long, Long> result = new LinkedHashMap<>();
        for (Long versionId : distinct) {
            result.put(versionId, 0L);
        }
        List<AiSessionSkill> pins = sessionSkillMapper.selectList(new LambdaQueryWrapper<AiSessionSkill>()
                .eq(AiSessionSkill::getStatus, SessionSkillStatus.ACTIVE)
                .in(AiSessionSkill::getVersionId, distinct));
        if (pins.isEmpty()) {
            return result;
        }
        Map<Long, SessionStateRef> states = sessionStateQuery.findStates(
                pins.stream().map(AiSessionSkill::getSessionId).filter(Objects::nonNull).distinct().toList());
        Map<Long, Set<Long>> sessionsByVersion = new HashMap<>();
        for (AiSessionSkill pin : pins) {
            SessionStateRef state = states.get(pin.getSessionId());
            if (state != null && state.status() == SessionStatus.ACTIVE) {
                sessionsByVersion.computeIfAbsent(pin.getVersionId(), key -> new HashSet<>())
                        .add(pin.getSessionId());
            }
        }
        for (Map.Entry<Long, Set<Long>> entry : sessionsByVersion.entrySet()) {
            result.put(entry.getKey(), (long) entry.getValue().size());
        }
        return result;
    }

    private static List<Long> distinctIds(Collection<Long> ids) {
        return ids.stream().filter(Objects::nonNull).distinct().toList();
    }

    private static List<Long> distinctPositiveIds(Collection<Long> ids) {
        return ids.stream().filter(id -> id != null && id > 0).distinct().toList();
    }

    private AiSessionSkill findPin(Long sessionId, Long skillId) {
        return sessionSkillMapper.selectOne(new LambdaQueryWrapper<AiSessionSkill>()
                .eq(AiSessionSkill::getSessionId, sessionId)
                .eq(AiSessionSkill::getSkillId, skillId)
                .last("LIMIT 1"));
    }

    private static boolean isPublishedAvailable(SkillVersionIdentity identity) {
        return identity != null && !identity.deleted() && PUBLISHED.equals(identity.status());
    }

    private static String truncateChars(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
