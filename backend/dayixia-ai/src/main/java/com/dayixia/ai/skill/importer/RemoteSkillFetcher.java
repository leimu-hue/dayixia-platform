package com.dayixia.ai.skill.importer;

import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.config.SkillImportProperties;
import com.dayixia.ai.skill.domain.SkillSourceLocation;
import com.dayixia.ai.skill.domain.SkillSourcePayload;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.kohsuke.github.GHRepository;
import org.kohsuke.github.GitHub;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;

/**
 * 远程技能下载：允许列表、逐跳重定向校验、大小与超时控制。
 *
 * <p>GitHub 来源的仓库读取（默认分支、zipball）交给 github-api，本类只保留字节读取与错误映射；
 * 通用 HTTPS 直链仍由本类手动下载，重定向由本类手动跟随：JDK 的自动跟随会跳过 host / scheme / IP 校验。
 * 不发送 {@code Accept-Encoding: gzip}，避免压缩响应绕过大小限制；不重试，一次导入最多下载一次。
 */
@Slf4j
@Component
public class RemoteSkillFetcher {

    /**
     * 重定向响应码区间。
     */
    private static final int REDIRECT_MIN = 300;
    private static final int REDIRECT_MAX = 399;
    /**
     * 成功响应码。
     */
    private static final int OK = 200;

    private final HttpClient httpClient;
    private final SkillImportProperties properties;
    private final SkillSourceLocator locator;
    private final RemoteUrlGuard guard;
    private final GitHub github;

    public RemoteSkillFetcher(HttpClient skillImportHttpClient, SkillImportProperties properties,
                              SkillSourceLocator locator, RemoteUrlGuard guard, GitHub github) {
        this.httpClient = skillImportHttpClient;
        this.properties = properties;
        this.locator = locator;
        this.guard = guard;
        this.github = github;
    }

    private static BusinessException failed(String detail) {
        return new BusinessException(ErrorCode.SKILL_IMPORT_FAILED, detail);
    }

    private static URI toUri(String url) {
        try {
            return URI.create(url);
        } catch (IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.SKILL_SOURCE_UNSUPPORTED, e, "url");
        }
    }

    /**
     * 下载远程技能包。
     *
     * @param url  远程地址
     * @param ref  分支 / 标签 / 提交，可为空
     * @param path 仓库内子路径，可为空
     * @return 取源结果（字节、合成文件名、来源信息）
     * @throws BusinessException 来源不允许、下载失败或超时
     */
    public SkillSourcePayload fetch(String url, String ref, String path) {
        SkillSourceLocation location = locator.locate(url, ref, path);
        if (location.sourceType() == SkillSourceType.GITHUB) {
            return fetchGithub(location);
        }
        byte[] bytes = download(location.sourceUrl());
        return new SkillSourcePayload(bytes, location.filename(), SkillSourceType.URL, location.sourceUrl(), "",
                "");
    }

    private SkillSourcePayload fetchGithub(SkillSourceLocation location) {
        String name = location.owner() + "/" + location.repo();
        GHRepository repository = repository(name);
        String resolvedRef = location.ref().isBlank() ? defaultBranch(repository, name) : location.ref();
        byte[] bytes = zipball(repository, resolvedRef, name);
        log.info("Skill package downloaded source=GITHUB repo={} ref={} bytes={}", name, resolvedRef, bytes.length);
        return new SkillSourcePayload(bytes, location.filename(), SkillSourceType.GITHUB, location.sourceUrl(),
                resolvedRef, location.path());
    }

    private GHRepository repository(String name) {
        try {
            return github.getRepository(name);
        } catch (IOException e) {
            throw failed(e, name);
        }
    }

    private String defaultBranch(GHRepository repository, String name) {
        String branch = repository.getDefaultBranch();
        if (branch == null || branch.isBlank()) {
            throw failed(name);
        }
        return branch;
    }

    private byte[] zipball(GHRepository repository, String ref, String name) {
        try {
            return repository.readZip(this::readLimited, ref);
        } catch (IOException e) {
            throw failed(e, name);
        }
    }

    /**
     * 底层 IO 失败转项目异常：超时单列错误码，其余保留 cause 与仓库名，堆栈交给日志落地。
     */
    private BusinessException failed(IOException cause, String name) {
        if (cause instanceof HttpTimeoutException || cause instanceof SocketTimeoutException) {
            return new BusinessException(ErrorCode.SKILL_IMPORT_TIMEOUT, cause);
        }
        log.warn("Skill package download failed repo={}", name, cause);
        return new BusinessException(ErrorCode.SKILL_IMPORT_FAILED, cause, name);
    }

    private byte[] download(String url) {
        URI current = toUri(url);
        for (int hop = 0; hop <= properties.maxRedirects(); hop++) {
            guard.validate(current);
            HttpRequest request = HttpRequest.newBuilder(current)
                    .timeout(properties.readTimeout())
                    .header("User-Agent", properties.userAgent())
                    .GET()
                    .build();
            try {
                HttpResponse<InputStream> response = httpClient.send(request,
                        HttpResponse.BodyHandlers.ofInputStream());
                try (InputStream body = response.body()) {
                    int status = response.statusCode();
                    if (status >= REDIRECT_MIN && status <= REDIRECT_MAX) {
                        String target = response.headers().firstValue("location").orElse("");
                        if (target.isBlank()) {
                            throw failed(current.getHost() + " HTTP " + status);
                        }
                        current = current.resolve(target);
                        continue;
                    }
                    if (status != OK) {
                        log.warn("Skill download failed host={} status={}", current.getHost(), status);
                        throw failed(current.getHost() + " HTTP " + status);
                    }
                    long declaredLength = response.headers().firstValueAsLong("content-length").orElse(-1L);
                    if (declaredLength > properties.maxPackageSize().toBytes()) {
                        throw new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED);
                    }
                    return readLimited(body);
                }
            } catch (HttpTimeoutException e) {
                throw new BusinessException(ErrorCode.SKILL_IMPORT_TIMEOUT, e);
            } catch (IOException e) {
                throw new BusinessException(ErrorCode.SKILL_IMPORT_FAILED, e, current.getHost());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new BusinessException(ErrorCode.SKILL_IMPORT_FAILED, e, current.getHost());
            }
        }
        throw new BusinessException(ErrorCode.SKILL_SOURCE_FORBIDDEN, "redirects");
    }

    private byte[] readLimited(InputStream body) throws IOException {
        long limit = properties.maxPackageSize().toBytes();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        long total = 0;
        int read;
        while ((read = body.read(buffer)) > 0) {
            total += read;
            if (total > limit) {
                throw new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED);
            }
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }
}
