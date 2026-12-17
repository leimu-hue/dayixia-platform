package com.dayixia.ai.support.archive.service;

import com.dayixia.ai.support.archive.enums.Kind;
import com.dayixia.ai.support.archive.exception.ArchiveException;
import com.dayixia.ai.support.archive.model.ArchiveLimits;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;

/**
 * 校验远程归档地址及其解析出的网络地址。
 */
public final class ArchiveUrlValidator {

    private static final int HTTPS_PORT = 443;

    /**
     * 按归档访问策略校验目标 URI。
     *
     * @param uri    待校验地址
     * @param limits 访问限制
     * @throws ArchiveException 地址不允许访问或主机解析失败时抛出
     */
    public void validate(URI uri, ArchiveLimits limits) {
        if (uri == null || !"https".equalsIgnoreCase(uri.getScheme()) || uri.getRawUserInfo() != null
                || (uri.getPort() != -1 && uri.getPort() != HTTPS_PORT)) {
            throw forbidden("scheme, credentials, or port");
        }
        String host = uri.getHost();
        if (host == null || !limits.allowedHosts().contains(host.toLowerCase(Locale.ROOT))) {
            throw forbidden("host");
        }
        if (!limits.allowLocalAddress()) {
            validateResolvedAddresses(host);
        }
    }

    private static void validateResolvedAddresses(String host) {
        try {
            for (InetAddress address : InetAddress.getAllByName(host)) {
                byte[] raw = address.getAddress();
                boolean uniqueLocal = raw.length == 16 && (raw[0] & 0xfe) == 0xfc;
                if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                        || address.isSiteLocalAddress() || address.isMulticastAddress() || uniqueLocal) {
                    throw forbidden("address");
                }
            }
        } catch (UnknownHostException e) {
            throw new ArchiveException(Kind.FAILED, "remote host could not be resolved", e);
        }
    }

    private static ArchiveException forbidden(String reason) {
        return new ArchiveException(Kind.FORBIDDEN, reason);
    }
}
