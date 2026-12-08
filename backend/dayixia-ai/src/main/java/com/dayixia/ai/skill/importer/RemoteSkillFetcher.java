package com.dayixia.ai.skill.importer;

import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.config.SkillImportProperties;
import com.dayixia.ai.skill.domain.SkillSourceLocation;
import com.dayixia.ai.skill.domain.SkillSourcePayload;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 远程技能下载：允许列表、逐跳重定向校验、大小与超时控制。
 *
 * <p>重定向由本类手动跟随：JDK 的自动跟随会跳过 host / scheme / IP 校验。
 * 不发送 {@code Accept-Encoding: gzip}，避免压缩响应绕过大小限制；不重试，一次导入最多下载一次。
 */
@Slf4j
@Component
public class RemoteSkillFetcher {

    /**
     * GitHub 接口版本头。
     */
    private static final String GITHUB_API_VERSION = "2022-11-28";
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
     * 默认分支字段名。
     */
    private static final String DEFAULT_BRANCH_FIELD = "default_branch";
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final HttpClient httpClient;
    private final SkillImportProperties properties;
    private final SkillSourceLocator locator;
    private final RemoteUrlGuard guard;
    private final ObjectMapper objectMapper;

    public RemoteSkillFetcher(HttpClient skillImportHttpClient, SkillImportProperties properties,
                              SkillSourceLocator locator, RemoteUrlGuard guard, ObjectMapper objectMapper) {
        this.httpClient = skillImportHttpClient;
        this.properties = properties;
        this.locator = locator;
        this.guard = guard;
        this.objectMapper = objectMapper;
    }

    private static BusinessException failed(URI uri, int status) {
        log.warn("Skill download failed host={} status={}", uri.getHost(), status);
        return new BusinessException(ErrorCode.SKILL_IMPORT_FAILED, uri.getHost() + " HTTP " + status);
    }

    private static URI toUri(String url) {
        try {
            return URI.create(url);
        } catch (IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.SKILL_SOURCE_UNSUPPORTED, e, "url");
        }
    }

    private static String encodeRef(String ref) {
        return URLEncoder.encode(ref, StandardCharsets.UTF_8);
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
        byte[] bytes = download(location.sourceUrl(), Map.of());
        return new SkillSourcePayload(bytes, location.filename(), SkillSourceType.URL, location.sourceUrl(), "",
                "");
    }

    private SkillSourcePayload fetchGithub(SkillSourceLocation location) {
        String resolvedRef = location.ref().isBlank() ? resolveDefaultBranch(location) : location.ref();
        String downloadUrl = properties.githubApiBaseUrl() + "/repos/" + location.owner() + "/" + location.repo()
                + "/zipball/" + encodeRef(resolvedRef);
        byte[] bytes = download(downloadUrl, githubHeaders());
        log.info("Skill package downloaded source=GITHUB repo={}/{} ref={} bytes={}", location.owner(),
                location.repo(), resolvedRef, bytes.length);
        return new SkillSourcePayload(bytes, location.filename(), SkillSourceType.GITHUB, location.sourceUrl(),
                resolvedRef, location.path());
    }

    private String resolveDefaultBranch(SkillSourceLocation location) {
        String apiUrl = properties.githubApiBaseUrl() + "/repos/" + location.owner() + "/" + location.repo();
        byte[] bytes = download(apiUrl, githubHeaders());
        try {
            Map<String, Object> body = objectMapper.readValue(new String(bytes, StandardCharsets.UTF_8), MAP_TYPE);
            Object branch = body.get(DEFAULT_BRANCH_FIELD);
            if (branch instanceof String value && !value.isBlank()) {
                return value;
            }
        } catch (JacksonException e) {
            throw new BusinessException(ErrorCode.SKILL_IMPORT_FAILED, e, location.owner() + "/" + location.repo());
        }
        throw new BusinessException(ErrorCode.SKILL_IMPORT_FAILED, location.owner() + "/" + location.repo());
    }

    private Map<String, String> githubHeaders() {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Accept", "application/vnd.github+json");
        headers.put("X-GitHub-Api-Version", GITHUB_API_VERSION);
        return headers;
    }

    private byte[] download(String url, Map<String, String> headers) {
        URI current = toUri(url);
        for (int hop = 0; hop <= properties.maxRedirects(); hop++) {
            guard.validate(current);
            HttpRequest.Builder builder = HttpRequest.newBuilder(current)
                    .timeout(properties.readTimeout())
                    .header("User-Agent", properties.userAgent())
                    .GET();
            headers.forEach(builder::header);
            try {
                HttpResponse<InputStream> response = httpClient.send(builder.build(),
                        HttpResponse.BodyHandlers.ofInputStream());
                try (InputStream body = response.body()) {
                    int status = response.statusCode();
                    if (status >= REDIRECT_MIN && status <= REDIRECT_MAX) {
                        String target = response.headers().firstValue("location").orElse("");
                        if (target.isBlank()) {
                            throw failed(current, status);
                        }
                        current = current.resolve(target);
                        continue;
                    }
                    if (status != OK) {
                        throw failed(current, status);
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
