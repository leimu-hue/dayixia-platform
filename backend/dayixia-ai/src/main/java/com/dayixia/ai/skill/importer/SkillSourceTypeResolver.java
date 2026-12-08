package com.dayixia.ai.skill.importer;

import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/**
 * 远程地址的来源类型判定。
 *
 * <p>只做「GitHub 主机识别 → GITHUB，其余 → URL」，不承载下载逻辑；
 * 两类来源共用同一个远程取源策略，差异收敛在 {@link RemoteSkillFetcher}。
 */
@Component
public class SkillSourceTypeResolver {

    /**
     * GitHub 网页主机。
     */
    private static final String GITHUB_HOST = "github.com";

    /**
     * 按地址判定来源类型。
     *
     * @param url 远程地址
     * @return GITHUB 或 URL
     * @throws BusinessException 地址无法解析（SKILL_SOURCE_UNSUPPORTED）
     */
    public SkillSourceType resolve(String url) {
        if (url == null || url.isBlank()) {
            throw new BusinessException(ErrorCode.SKILL_SOURCE_UNSUPPORTED, "url");
        }
        try {
            return resolve(new URI(url.trim()));
        } catch (URISyntaxException e) {
            throw new BusinessException(ErrorCode.SKILL_SOURCE_UNSUPPORTED, e, "url");
        }
    }

    /**
     * 按已解析地址判定来源类型。
     *
     * @param uri 远程地址
     * @return GITHUB 或 URL
     */
    public SkillSourceType resolve(URI uri) {
        String host = uri.getHost();
        return host != null && GITHUB_HOST.equals(host.toLowerCase(Locale.ROOT))
                ? SkillSourceType.GITHUB
                : SkillSourceType.URL;
    }
}
