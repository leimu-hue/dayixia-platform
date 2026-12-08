package com.dayixia.ai.skill.importer;

import com.dayixia.ai.skill.config.SkillImportProperties;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;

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

    /**
     * 允许的端口。
     */
    private static final int HTTPS_PORT = 443;

    private final SkillImportProperties properties;

    private static boolean isBlocked(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return true;
        }
        byte[] raw = address.getAddress();
        // fc00::/7：IPv6 唯一本地地址
        return raw.length == 16 && (raw[0] & 0xFE) == 0xFC;
    }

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
        if (uri == null || !"https".equalsIgnoreCase(uri.getScheme())) {
            throw forbidden("scheme");
        }
        if (uri.getRawUserInfo() != null) {
            throw forbidden("userinfo");
        }
        if (uri.getPort() != -1 && uri.getPort() != HTTPS_PORT) {
            throw forbidden("port");
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw forbidden("host");
        }
        if (!properties.allowedHosts().contains(host.toLowerCase(Locale.ROOT))) {
            throw forbidden("host");
        }
        if (!properties.allowLocalAddress()) {
            validateAddress(host);
        }
    }

    private void validateAddress(String host) {
        InetAddress[] addresses;
        try {
            addresses = InetAddress.getAllByName(host);
        } catch (UnknownHostException e) {
            throw new BusinessException(ErrorCode.SKILL_IMPORT_FAILED, e, host);
        }
        for (InetAddress address : addresses) {
            if (isBlocked(address)) {
                throw forbidden("address");
            }
        }
    }
}
