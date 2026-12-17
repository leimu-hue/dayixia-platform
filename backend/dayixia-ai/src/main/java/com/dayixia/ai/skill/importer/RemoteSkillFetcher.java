package com.dayixia.ai.skill.importer;

import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.config.SkillImportProperties;
import com.dayixia.ai.skill.domain.SkillSourceDownload;
import com.dayixia.ai.skill.domain.SkillSourceLocation;
import com.dayixia.ai.skill.domain.SkillSourcePayload;
import com.dayixia.ai.support.archive.exception.ArchiveException;
import com.dayixia.ai.support.archive.model.ArchiveDownloadResult;
import com.dayixia.ai.support.archive.service.ZipballDownloader;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.kohsuke.github.GitHub;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.OutputStream;
import java.net.URI;

@Slf4j
@Component
public class RemoteSkillFetcher {

    private final SkillImportProperties properties;
    private final SkillSourceLocator locator;
    private final GitHub github;
    private final ZipballDownloader downloader;

    @Autowired
    public RemoteSkillFetcher(SkillImportProperties properties, SkillSourceLocator locator, GitHub github,
                              ZipballDownloader downloader) {
        this.properties = properties;
        this.locator = locator;
        this.github = github;
        this.downloader = downloader;
    }

    private static BusinessException mapArchiveException(ArchiveException exception) {
        ErrorCode errorCode = switch (exception.kind()) {
            case FORBIDDEN -> ErrorCode.SKILL_SOURCE_FORBIDDEN;
            case TIMEOUT -> ErrorCode.SKILL_IMPORT_TIMEOUT;
            case TOO_LARGE -> ErrorCode.FILE_SIZE_EXCEEDED;
            case INVALID -> ErrorCode.SKILL_PACKAGE_INVALID;
            case FAILED -> ErrorCode.SKILL_IMPORT_FAILED;
        };
        return new BusinessException(errorCode, exception, "remote source");
    }

    public SkillSourceDownload fetchTo(String url, String ref, String path, OutputStream target) {
        SkillSourceLocation location = locator.locate(url, ref, path);
        try {
            if (location.sourceType() == SkillSourceType.GITHUB) {
                ArchiveDownloadResult result = downloader.downloadGitHub(github, location.owner(),
                        location.repo(), location.ref(), target, properties.archiveLimits());
                log.info("Skill package downloaded source=GITHUB repo={}/{} ref={} bytes={}",
                        location.owner(), location.repo(), result.resolvedRef(), result.bytes());
                return new SkillSourceDownload(
                        new SkillSourcePayload(SkillSourceType.GITHUB, location.sourceUrl(), result.resolvedRef(),
                                location.scanRoot()),
                        location.filename(), result.bytes());
            }
            ArchiveDownloadResult result = downloader.download(URI.create(location.sourceUrl()), target,
                    properties.archiveLimits());
            return new SkillSourceDownload(
                    new SkillSourcePayload(SkillSourceType.URL, location.sourceUrl(), "", location.scanRoot()),
                    location.filename(), result.bytes());
        } catch (ArchiveException e) {
            throw mapArchiveException(e);
        }
    }
}
