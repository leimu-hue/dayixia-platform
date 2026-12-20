package com.dayixia.ai.workspace.impl;

import com.dayixia.ai.skill.api.SkillVersionQuery;
import com.dayixia.ai.skill.api.model.SkillCatalogItemVO;
import com.dayixia.ai.skill.api.model.SkillPublishedSummary;
import com.dayixia.ai.skill.api.model.SkillRuntimeSnapshot;
import com.dayixia.ai.skill.api.model.SkillVersionDefinition;
import com.dayixia.ai.skill.api.model.SkillVersionFileVO;
import com.dayixia.ai.skill.api.model.SkillVersionIdentity;
import com.dayixia.ai.skill.domain.SkillDefinition;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.ai.skill.entity.AiSkillFile;
import com.dayixia.ai.skill.service.SkillContentRenderer;
import com.dayixia.ai.support.archive.exception.ArchiveException;
import com.dayixia.ai.support.archive.util.ArchivePaths;
import com.dayixia.ai.skill.api.model.SkillUseMeta;
import com.dayixia.ai.workspace.api.SessionSkillCatalog;
import com.dayixia.ai.workspace.api.SessionSkillService;
import com.dayixia.ai.workspace.api.model.*;
import com.dayixia.ai.workspace.converter.WorkspaceConverter;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.regex.Pattern;

/**
 * 会话感知技能目录、加载与历史回放实现。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SessionSkillCatalogServiceImpl implements SessionSkillCatalog {

    private static final Pattern NAME_PATTERN = Pattern.compile("^[a-z0-9]+(?:-[a-z0-9]+)*$");
    private static final int MAX_INJECTION_COUNT = 10;
    private static final int MAX_RESOURCE_PATH_LENGTH = 255;
    private static final String PUBLISHED = "PUBLISHED";

    private final SkillVersionQuery versionQuery;
    private final SessionSkillService sessionSkillService;
    private final SkillContentRenderer renderer;
    private final MessageSource messageSource;
    private final WorkspaceConverter converter;

    @Override
    @Transactional
    public SkillLoadResult loadForSession(Long sessionId, String name, Collection<String> mountedNames) {
        validateSessionAndName(sessionId, name, mountedNames);
        SkillRuntimeSnapshot skill = requireEnabledSkill(name);
        Long versionId = sessionSkillService.resolveVersion(sessionId, name, mountedNames);
        SkillVersionDefinition definition = versionQuery.loadVersionDefinition(versionId);
        String rendered = renderContent(skill, definition, name);
        String skillName = definition.skillName() == null || definition.skillName().isBlank()
                ? name : definition.skillName();
        int revision = definition.revision() == null ? 0 : definition.revision();
        String digest = safe(versionQuery.findVersionDigest(versionId));
        SkillUseMeta usage = new SkillUseMeta(skill.id(), skillName, versionId, revision, digest, "");
        return new SkillLoadResult(rendered, usage);
    }

    @Override
    @Transactional
    public SkillResourceResult readResourceForSession(Long sessionId, String name, String path,
                                                      Collection<String> mountedNames) {
        validateSessionAndName(sessionId, name, mountedNames);
        String normalizedPath = normalizeResourcePath(path);
        SkillRuntimeSnapshot skill = requireEnabledSkill(name);
        Long versionId = sessionSkillService.resolveVersion(sessionId, name, mountedNames);
        SkillVersionDefinition definition = versionQuery.loadVersionDefinition(versionId);
        if (definition.files() == null || definition.files().stream()
                .noneMatch(file -> normalizedPath.equals(file.path()))) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, normalizedPath);
        }
        String content = versionQuery.readVersionResource(versionId, normalizedPath);
        String skillName = definition.skillName() == null || definition.skillName().isBlank()
                ? name : definition.skillName();
        int revision = definition.revision() == null ? 0 : definition.revision();
        String digest = safe(versionQuery.findVersionDigest(versionId));
        SkillUseMeta usage = new SkillUseMeta(skill.id(), skillName, versionId, revision, digest, normalizedPath);
        return new SkillResourceResult(content, usage);
    }

    @Override
    @Transactional
    public String renderForNames(Long sessionId, Collection<String> names, Collection<String> mountedNames) {
        if (names == null || names.isEmpty()) {
            return "";
        }
        Set<String> distinct = new LinkedHashSet<>(names);
        if (distinct.size() > MAX_INJECTION_COUNT) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "names");
        }
        List<String> blocks = new ArrayList<>(distinct.size());
        for (String name : distinct) {
            blocks.add(loadForSession(sessionId, name, mountedNames).rendered());
        }
        return String.join("\n\n", blocks);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SkillCatalogItemVO> listForSession(Long sessionId, Collection<String> mountedNames) {
        if (mountedNames == null || mountedNames.isEmpty()) {
            return List.of();
        }
        if (sessionId == null || sessionId <= 0) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "sessionId");
        }
        List<SkillPublishedSummary> summaries = versionQuery.listEnabledPublishedByNames(mountedNames);
        if (summaries == null || summaries.isEmpty()) {
            return List.of();
        }
        List<Long> skillIds = summaries.stream().map(SkillPublishedSummary::id).filter(Objects::nonNull).toList();
        Map<Long, String> pinned = skillIds.isEmpty() ? Map.of()
                : sessionSkillService.pinnedDescriptions(sessionId, skillIds);
        List<SkillCatalogItemVO> items = new ArrayList<>(summaries.size());
        for (SkillPublishedSummary summary : summaries) {
            String description;
            if (summary.id() != null && pinned.containsKey(summary.id())) {
                description = pinned.get(summary.id());
            } else {
                description = summary.description() == null ? "" : summary.description();
            }
            items.add(new SkillCatalogItemVO(summary.name(), description));
        }
        return List.copyOf(items);
    }

    @Override
    @Transactional(readOnly = true)
    public String renderCatalog(Long sessionId, Collection<String> mountedNames) {
        List<SkillCatalogItemVO> items = listForSession(sessionId, mountedNames);
        if (items.isEmpty()) {
            return "";
        }
        return renderer.renderCatalog(items);
    }

    @Override
    @Transactional(readOnly = true)
    public SkillReplayResult reloadForReplay(SkillReplayRequest request, Collection<String> mountedSkillNames) {
        if (request == null) {
            return unavailable("", 0, null);
        }
        String recordedName = request.skillName() == null ? "" : request.skillName();
        int recordedRevision = request.revision() == null ? 0 : request.revision();
        if (recordedName.isBlank() || !NAME_PATTERN.matcher(recordedName).matches()) {
            return unavailable(recordedName, recordedRevision, request.versionId());
        }
        if (mountedSkillNames == null || !mountedSkillNames.contains(recordedName)) {
            return unavailable(recordedName, recordedRevision, request.versionId());
        }
        if (request.skillId() == null || request.skillId() <= 0
                || request.versionId() == null || request.versionId() <= 0) {
            return unavailable(recordedName, recordedRevision, request.versionId());
        }
        SkillRuntimeSnapshot skill = versionQuery.findSkillRaw(request.skillId());
        if (skill == null || skill.deleted() || skill.status() != EnabledStatus.ENABLED) {
            return unavailable(recordedName, recordedRevision, request.versionId());
        }
        SkillVersionIdentity identity = versionQuery.findVersionRevision(request.versionId());
        if (identity == null || identity.deleted() || !PUBLISHED.equals(identity.status())
                || (identity.skillId() != null && !identity.skillId().equals(request.skillId()))) {
            return unavailable(recordedName, recordedRevision, request.versionId());
        }
        if (request.digest() != null && !request.digest().isBlank()) {
            String currentDigest = safe(versionQuery.findVersionDigest(request.versionId()));
            if (!request.digest().equals(currentDigest)) {
                return unavailable(recordedName, recordedRevision, request.versionId());
            }
        }
        try {
            SkillVersionDefinition definition = versionQuery.loadVersionDefinition(request.versionId());
            String path = request.path();
            if (path == null || path.isBlank()) {
                String rendered = renderContent(skill, definition, recordedName);
                return new SkillReplayResult(true, rendered);
            }
            String normalized = normalizeResourcePathQuietly(path);
            if (normalized == null || definition.files() == null || definition.files().stream()
                    .noneMatch(file -> normalized.equals(file.path()))) {
                return unavailable(recordedName, recordedRevision, request.versionId());
            }
            String content = versionQuery.readVersionResource(request.versionId(), normalized);
            return new SkillReplayResult(true, content == null ? "" : content);
        } catch (RuntimeException e) {
            log.warn("Skill replay reload failed skillId={} versionId={} path={}",
                    request.skillId(), request.versionId(), request.path(), e);
            return unavailable(recordedName, recordedRevision, request.versionId());
        }
    }

    private void validateSessionAndName(Long sessionId, String name, Collection<String> mountedNames) {
        if (sessionId == null || sessionId <= 0) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "sessionId");
        }
        String skillName = name == null ? "" : name;
        if (!NAME_PATTERN.matcher(skillName).matches()) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, skillName);
        }
        if (mountedNames == null || !mountedNames.contains(skillName)) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, skillName);
        }
    }

    private SkillRuntimeSnapshot requireEnabledSkill(String name) {
        SkillRuntimeSnapshot skill = versionQuery.findSkillRawByName(name);
        if (skill == null || skill.deleted()) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, name);
        }
        if (skill.status() != EnabledStatus.ENABLED) {
            throw new BusinessException(ErrorCode.SKILL_NOT_AVAILABLE);
        }
        if (skill.currentVersionId() == null || skill.currentVersionId() <= 0) {
            throw new BusinessException(ErrorCode.SKILL_NOT_AVAILABLE);
        }
        return skill;
    }

    private String renderContent(SkillRuntimeSnapshot snapshot, SkillVersionDefinition definition, String fallbackName) {
        String name = definition.skillName() == null || definition.skillName().isBlank()
                ? (snapshot.name() == null || snapshot.name().isBlank() ? fallbackName : snapshot.name())
                : definition.skillName();
        AiSkill skill = converter.toSkillEntity(snapshot.id(), name, definition.description());
        List<AiSkillFile> files = new ArrayList<>();
        if (definition.files() != null) {
            for (SkillVersionFileVO source : definition.files()) {
                if (source == null) {
                    continue;
                }
                files.add(converter.toSkillFileEntity(snapshot.id(), definition.versionId(), source));
            }
        }
        SkillDefinition skillDefinition = new SkillDefinition(skill,
                definition.entryContent() == null ? "" : definition.entryContent(), files,
                definition.versionId() == null ? 0L : definition.versionId());
        return renderer.renderSkillContent(skillDefinition);
    }

    private SkillReplayResult unavailable(String name, int revision, Long versionId) {
        String safeName = name == null ? "" : name;
        if (safeName.codePointCount(0, safeName.length()) > 64) {
            safeName = safeName.substring(0, safeName.offsetByCodePoints(0, 64));
        }
        Object version = revision > 0 ? revision : (versionId == null ? 0 : versionId);
        String message = messageSource.getMessage("skill.replay.unavailable", new Object[]{safeName, version},
                "skill content unavailable", LocaleContextHolder.getLocale());
        return new SkillReplayResult(false, "[skill content unavailable: " + message + "]");
    }

    private String normalizeResourcePath(String path) {
        try {
            return ArchivePaths.requireSafeEntryPath(path, MAX_RESOURCE_PATH_LENGTH);
        } catch (ArchiveException e) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, e, path == null ? "" : path);
        }
    }

    private String normalizeResourcePathQuietly(String path) {
        try {
            return ArchivePaths.requireSafeEntryPath(path, MAX_RESOURCE_PATH_LENGTH);
        } catch (ArchiveException e) {
            return null;
        }
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}
