package com.dayixia.ai.skill.service;

import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.api.model.SkillImportResultVO;
import com.dayixia.ai.skill.api.model.SkillRemoteImportRequest;
import com.dayixia.ai.skill.domain.SkillPackage;
import com.dayixia.ai.skill.domain.SkillSourceCommand;
import com.dayixia.ai.skill.domain.SkillSourcePayload;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.ai.skill.importer.SkillPackageReader;
import com.dayixia.ai.skill.importer.SkillSourceTypeResolver;
import com.dayixia.ai.skill.importer.exception.SkillPathRequiredException;
import com.dayixia.ai.skill.importer.source.SkillSourceStrategy;
import com.dayixia.ai.skill.importer.source.SkillSourceStrategyRegistry;
import com.dayixia.ai.skill.mapper.AiSkillMapper;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 导入编排：取源 → 解析 → 写入。
 *
 * <p>网络下载在事务外，只有索引写入进入事务；多技能包未指定 path 时返回候选清单且不写入任何数据。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SkillImportService {

    private final SkillSourceStrategyRegistry strategyRegistry;
    private final SkillSourceTypeResolver sourceTypeResolver;
    private final SkillPackageReader packageReader;
    private final SkillPackageWriter packageWriter;
    private final AiSkillMapper skillMapper;

    /**
     * 上传导入。
     *
     * @param file      上传文件（zip / md / markdown）
     * @param path      包内技能子路径，可为空
     * @param overwrite 是否覆盖同名技能
     * @return 导入结果
     */
    public SkillImportResultVO importUpload(MultipartFile file, String path, boolean overwrite) {
        return importPackage(new SkillSourceCommand(file, null, null, path), SkillSourceType.UPLOAD, path, overwrite);
    }

    /**
     * 远程导入。
     *
     * @param request 远程导入入参
     * @return 导入结果
     */
    public SkillImportResultVO importRemote(SkillRemoteImportRequest request) {
        SkillSourceType sourceType = sourceTypeResolver.resolve(request.url());
        boolean overwrite = Boolean.TRUE.equals(request.overwrite());
        SkillSourceCommand command = new SkillSourceCommand(null, request.url(), request.ref(), request.path());
        return importPackage(command, sourceType, request.path(), overwrite);
    }

    /**
     * 按库内来源信息重新同步。
     *
     * @param id 技能 ID
     * @return 同步结果；摘要相同返回 changed = false
     * @throws BusinessException 技能不存在、来源不支持同步或同步内容改名
     */
    public SkillImportResultVO resync(Long id) {
        AiSkill skill = skillMapper.selectDetailById(id);
        if (skill == null) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, id);
        }
        if (!skill.isResyncable()) {
            throw new BusinessException(ErrorCode.SKILL_SOURCE_NOT_SYNCABLE);
        }
        SkillSourceStrategy strategy = strategyRegistry.get(skill.getSourceType());
        if (!strategy.supportsResync()) {
            throw new BusinessException(ErrorCode.SKILL_SOURCE_NOT_SYNCABLE);
        }
        SkillSourcePayload payload = strategy.resync(skill);
        SkillPackage pkg;
        try {
            pkg = packageReader.read(payload.bytes(), payload.filename(), skill.getSourcePath());
        } catch (SkillPathRequiredException e) {
            throw new BusinessException(ErrorCode.SKILL_PACKAGE_AMBIGUOUS, e);
        }
        if (!pkg.frontmatter().name().equals(skill.getName())) {
            throw new BusinessException(ErrorCode.SKILL_RESYNC_NAME_MISMATCH);
        }
        SkillImportResultVO result = packageWriter.write(pkg, payload, true);
        log.info("Skill resynced name={} changed={} revision={}", skill.getName(), result.changed(),
                result.skill() == null ? null : result.skill().revision());
        return result;
    }

    private SkillImportResultVO importPackage(SkillSourceCommand command, SkillSourceType sourceType, String path,
                                              boolean overwrite) {
        SkillSourceStrategy strategy = strategyRegistry.get(sourceType);
        SkillSourcePayload payload = strategy.fetch(command);
        String requestedPath = payload.sourcePath() == null || payload.sourcePath().isBlank()
                ? path
                : payload.sourcePath();
        try {
            SkillPackage pkg = packageReader.read(payload.bytes(), payload.filename(), requestedPath);
            SkillImportResultVO result = packageWriter.write(pkg, payload, overwrite);
            log.info("Skill imported source={} name={} created={} changed={} bytes={}", sourceType.code(),
                    pkg.frontmatter().name(), result.created(), result.changed(), payload.bytes().length);
            return result;
        } catch (SkillPathRequiredException e) {
            log.info("Skill import needs path source={} candidates={}", sourceType.code(), e.candidates().size());
            return new SkillImportResultVO(null, false, false, true, List.copyOf(e.candidates()),
                    List.copyOf(e.warnings()));
        }
    }
}
