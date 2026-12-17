package com.dayixia.ai.skill.importer;

import com.dayixia.ai.skill.config.SkillImportProperties;
import com.dayixia.ai.support.archive.enums.Kind;
import com.dayixia.ai.support.archive.exception.ArchiveException;
import com.dayixia.ai.support.archive.service.ArchiveUrlValidator;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.net.URI;

/**
 * 远程地址守卫：协议、主机允许列表与地址段校验。
 *
 * <p>允许列表是主防线，IP 段校验是纵深防御：把导入接口变成内网探测入口的代价太高，
 * 因此每一跳（含重定向）都重新校验。DNS 重绑定无法完全消除，作为残余风险记录在需求文档。
 *
 * <p>{@code allowLocalAddress} 打开时跳过地址段校验，只为开发画像服务：本机 GitHub 加速代理
 * （Watt Toolkit / Steam++ 之类）会把 github.com 写进 hosts 指向 127.0.0.1，这段校验会把它判成内网探测。
 * 生产必须是 {@code false}。
 */
@Component
@RequiredArgsConstructor
public class RemoteUrlGuard {

    private final SkillImportProperties properties;
    private final ArchiveUrlValidator validator = new ArchiveUrlValidator();

    private static BusinessException forbidden(String detail) {
        return new BusinessException(ErrorCode.SKILL_SOURCE_FORBIDDEN, detail);
    }

    /**
     * 校验一个远程地址是否允许访问。
     *
     * @param uri 待校验地址
     * @throws BusinessException 协议、主机、端口或地址段不允许（SKILL_SOURCE_FORBIDDEN），
     *                           或主机无法解析（SKILL_IMPORT_FAILED）；开启 {@code allowLocalAddress}
     *                           时不校验地址段
     */
    public void validate(URI uri) {
        try {
            validator.validate(uri, properties.archiveLimits());
        } catch (ArchiveException e) {
            if (e.kind() == Kind.FORBIDDEN) {
                throw forbidden(e.getMessage());
            }
            throw new BusinessException(ErrorCode.SKILL_IMPORT_FAILED, e, uri == null ? "" : uri.getHost());
        }
    }
}
