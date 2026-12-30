package com.dayixia.ai.skill.importer;

import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.domain.SkillSourceLocation;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 远程地址解析：把 GitHub 仓库 / 目录 / 文件地址与通用 HTTPS 直链拆成可下载的定位信息。
 *
 * <p>本类只做地址解析，不做访问校验：scheme / 主机 / 端口 / 地址段的校验统一放在真正建连处，
 * 即 {@link RemoteUrlGuard} 与 {@link RemoteSkillFetcher} 的直链下载循环，避免重复校验。
 * {@code blob} 指向 {@code .md} 时取父目录，保证资源随包一起导入。
 */
@Component
public class SkillSourceLocator {

    /**
     * GitHub 仓库所有者与仓库名允许的字符。
     */
    private static final Pattern REPOSITORY_PART = Pattern.compile("[A-Za-z0-9._-]+");
    /**
     * 分支 / 标签 / 提交允许的字符。
     */
    private static final Pattern REF_PART = Pattern.compile("[A-Za-z0-9._/-]+");
    /**
     * GitHub tree 路径关键字。
     */
    private static final String TREE = "tree";
    /**
     * GitHub blob 路径关键字。
     */
    private static final String BLOB = "blob";
    /**
     * GitHub 网页主机。
     */
    private static final String GITHUB_HOST = "github.com";
    /**
     * 直链允许的扩展名。
     */
    private static final List<String> DIRECT_EXTENSIONS = List.of(".zip", ".md");

    /**
     * 判断 GitHub 地址是否是仓库 / tree / blob 形态；直接以 zip / md 结尾的地址按直链处理。
     */
    private static boolean isGithubPage(String path) {
        List<String> segments = segments(path);
        boolean treeOrBlob = segments.size() >= 3 && (TREE.equals(segments.get(2)) || BLOB.equals(segments.get(2)));
        return treeOrBlob || !endsWithDirectExtension(path);
    }

    private static boolean endsWithDirectExtension(String path) {
        String lower = path == null ? "" : path.toLowerCase(Locale.ROOT);
        return DIRECT_EXTENSIONS.stream().anyMatch(lower::endsWith);
    }

    private static URI parse(String url) {
        if (url == null || url.isBlank()) {
            throw new BusinessException(ErrorCode.SKILL_SOURCE_UNSUPPORTED, "url");
        }
        try {
            return new URI(url.trim());
        } catch (URISyntaxException e) {
            throw new BusinessException(ErrorCode.SKILL_SOURCE_UNSUPPORTED, e, "url");
        }
    }

    private static String normalizeUrl(URI uri) {
        String host = requireHost(uri);
        try {
            return new URI("https", null, host, -1, uri.getPath(), null, null).toString();
        } catch (URISyntaxException e) {
            throw new BusinessException(ErrorCode.SKILL_SOURCE_UNSUPPORTED, e, "url");
        }
    }

    private static String requireHost(URI uri) {
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw unsupported();
        }
        return host.toLowerCase(Locale.ROOT);
    }

    private static List<String> segments(String path) {
        List<String> segments = new ArrayList<>();
        if (path == null) {
            return segments;
        }
        for (String segment : path.split("/")) {
            if (!segment.isBlank()) {
                segments.add(segment);
            }
        }
        return segments;
    }

    private static String stripGitSuffix(String repo) {
        return repo.toLowerCase(Locale.ROOT).endsWith(".git")
                ? repo.substring(0, repo.length() - 4)
                : repo;
    }

    private static BusinessException unsupported() {
        return new BusinessException(ErrorCode.SKILL_SOURCE_UNSUPPORTED);
    }

    /**
     * 解析远程地址。
     *
     * @param url          远程地址
     * @param refOverride  请求参数中的 ref，优先于地址中的值
     * @param pathOverride 请求参数中的 path（来源内子目录 / 扫描根），优先于地址中的值
     * @return 来源定位信息
     * @throws BusinessException 地址不合法或来源不支持
     */
    public SkillSourceLocation locate(String url, String refOverride, String pathOverride) {
        URI uri = parse(url);
        String host = requireHost(uri);
        if (GITHUB_HOST.equals(host) && isGithubPage(uri.getPath())) {
            return locateGithub(uri, refOverride, pathOverride);
        }
        return locateDirect(uri, pathOverride);
    }

    private SkillSourceLocation locateGithub(URI uri, String refOverride, String pathOverride) {
        List<String> segments = segments(uri.getPath());
        if (segments.size() < 2) {
            throw unsupported();
        }
        String owner = segments.get(0);
        String repo = stripGitSuffix(segments.get(1));
        if (!REPOSITORY_PART.matcher(owner).matches() || !REPOSITORY_PART.matcher(repo).matches()) {
            throw unsupported();
        }
        String ref = "";
        String scanRoot = "";
        if (segments.size() > 2) {
            String kind = segments.get(2);
            if ((!TREE.equals(kind) && !BLOB.equals(kind)) || segments.size() < 4) {
                throw unsupported();
            }
            ref = segments.get(3);
            scanRoot = String.join("/", segments.subList(4, segments.size()));
            if (BLOB.equals(kind) && scanRoot.toLowerCase(Locale.ROOT).endsWith(".md")) {
                scanRoot = SkillPaths.parentOf(scanRoot);
            }
        }
        if (refOverride != null && !refOverride.isBlank()) {
            ref = refOverride.trim();
        }
        scanRoot = SkillPaths.normalizeRelative(pathOverride != null && !pathOverride.isBlank() ? pathOverride : scanRoot);
        if (!ref.isEmpty() && !REF_PART.matcher(ref).matches()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "ref");
        }
        return new SkillSourceLocation(SkillSourceType.GITHUB, normalizeUrl(uri), owner, repo, ref, scanRoot,
                repo + ".zip");
    }

    /**
     * 直链：{@code path} 只对压缩包生效，作为包内子目录与扫描根；单文件 {@code SKILL.md} 忽略该值。
     */
    private SkillSourceLocation locateDirect(URI uri, String pathOverride) {
        String path = uri.getPath() == null ? "" : uri.getPath();
        if (!endsWithDirectExtension(path)) {
            throw unsupported();
        }
        String filename = SkillPaths.fileNameOf(path);
        String scanRoot = filename.toLowerCase(Locale.ROOT).endsWith(".md")
                ? ""
                : SkillPaths.normalizeRelative(pathOverride);
        return new SkillSourceLocation(SkillSourceType.URL, normalizeUrl(uri), "", "", "", scanRoot, filename);
    }
}
