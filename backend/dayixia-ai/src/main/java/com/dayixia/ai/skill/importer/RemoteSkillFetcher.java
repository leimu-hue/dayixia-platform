package com.dayixia.ai.skill.importer;

import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.config.SkillImportProperties;
import com.dayixia.ai.skill.domain.SkillSourceDownload;
import com.dayixia.ai.skill.domain.SkillSourceLocation;
import com.dayixia.ai.skill.domain.SkillSourcePayload;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.kohsuke.github.GHRepository;
import org.kohsuke.github.GitHub;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * 远程技能下载：允许列表、逐跳重定向校验、大小与超时控制。
 *
 * <p>GitHub 来源的仓库读取（默认分支、zipball）交给 github-api，通用 HTTPS 直链由本类手动下载；
 * 两者都按固定缓冲区流式写入暂存文件，不再把响应读成字节数组。重定向必须手动跟随：
 * JDK 的自动跟随会跳过 host / scheme / IP 校验。不发送 {@code Accept-Encoding: gzip}，
 * 避免压缩响应绕过大小限制；不重试，一次准备最多下载一次。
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
    /**
     * 落盘缓冲区大小。
     */
    private static final int BUFFER_SIZE = 8 * 1024;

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
     * 下载远程技能包并写入暂存文件。
     *
     * @param url    远程地址
     * @param ref    分支 / 标签 / 提交，可为空
     * @param path   来源内子目录（GITHUB 为仓库内子目录，URL 直链为包内子目录），可为空
     * @param target 暂存区来源包目标路径
     * @return 取源结果
     * @throws BusinessException 来源不允许、下载失败、超时或超过大小上限
     */
    public SkillSourceDownload fetchTo(String url, String ref, String path, Path target) {
        SkillSourceLocation location = locator.locate(url, ref, path);
        if (location.sourceType() == SkillSourceType.GITHUB) {
            return fetchGithub(location, target);
        }
        long bytes = download(location.sourceUrl(), target);
        return new SkillSourceDownload(
                new SkillSourcePayload(SkillSourceType.URL, location.sourceUrl(), "", location.scanRoot()),
                location.filename(), bytes);
    }

    private SkillSourceDownload fetchGithub(SkillSourceLocation location, Path target) {
        String name = location.owner() + "/" + location.repo();
        GHRepository repository = repository(name);
        String resolvedRef = location.ref().isBlank() ? defaultBranch(repository, name) : location.ref();
        long bytes = zipball(repository, resolvedRef, target, name);
        log.info("Skill package downloaded source=GITHUB repo={} ref={} bytes={}", name, resolvedRef, bytes);
        return new SkillSourceDownload(
                new SkillSourcePayload(SkillSourceType.GITHUB, location.sourceUrl(), resolvedRef,
                        location.scanRoot()),
                location.filename(), bytes);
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

    /**
     * zipball 直接落盘，读取时即执行大小上限。
     */
    private long zipball(GHRepository repository, String ref, Path target, String name) {
        try {
            return repository.readZip(input -> copyLimited(input, target), ref);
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

    private long download(String url, Path target) {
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
                        String location = response.headers().firstValue("location").orElse("");
                        if (location.isBlank()) {
                            throw failed(current.getHost() + " HTTP " + status);
                        }
                        current = current.resolve(location);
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
                    return copyLimited(body, target);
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

    private long copyLimited(InputStream body, Path target) throws IOException {
        long limit = properties.maxPackageSize().toBytes();
        long total = 0;
        byte[] buffer = new byte[BUFFER_SIZE];
        try (OutputStream output = Files.newOutputStream(target, StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
            int read;
            while ((read = body.read(buffer)) > 0) {
                total += read;
                if (total > limit) {
                    throw new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED);
                }
                output.write(buffer, 0, read);
            }
        }
        return total;
    }
}
