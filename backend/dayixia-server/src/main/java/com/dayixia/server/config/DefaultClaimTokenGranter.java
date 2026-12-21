package com.dayixia.server.config;

import com.dayixia.ai.runtime.config.ChatProperties;
import com.dayixia.ai.workspace.config.ProjectImportProperties;
import com.dayixia.ai.workspace.config.ProjectProperties;
import com.dayixia.common.claim.ClaimGrant;
import com.dayixia.common.claim.ClaimTokenGranter;
import com.dayixia.common.enums.ClaimDomain;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * 持有者凭证统一授予实现。
 *
 * <p>令牌格式、授予时间秒级口径与领域租约映射集中在这里维护；业务服务只围绕
 * {@link ClaimTokenGranter#grant(ClaimDomain)} 获取结果，不自行拼装凭证或计算租约时长。
 */
@Component
public class DefaultClaimTokenGranter implements ClaimTokenGranter {

    /**
     * 项目导入租约相对导入总超时的额外余量。
     */
    static final Duration IMPORT_LEASE_GRACE = Duration.ofMinutes(1);
    /**
     * 项目目录清理、文件资源清理与技能暂存清理的固定租约时长。
     */
    static final Duration CLEANUP_LEASE = Duration.ofMinutes(10);

    private final ChatProperties chatProperties;
    private final ProjectImportProperties importProperties;

    @Autowired
    public DefaultClaimTokenGranter(ChatProperties chatProperties, ProjectProperties projectProperties) {
        this(chatProperties, projectProperties.importConfig());
    }

    public DefaultClaimTokenGranter(ChatProperties chatProperties, ProjectImportProperties importProperties) {
        this.chatProperties = chatProperties;
        this.importProperties = importProperties;
    }

    @Override
    public ClaimGrant grant(ClaimDomain domain) {
        if (domain == null) {
            throw new IllegalArgumentException("claim domain is required");
        }
        LocalDateTime grantedAt = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        LocalDateTime leaseExpiresAt = grantedAt.plus(leaseDuration(domain));
        return new ClaimGrant(UUID.randomUUID().toString(), grantedAt, leaseExpiresAt);
    }

    private Duration leaseDuration(ClaimDomain domain) {
        return switch (domain) {
            case SESSION_GENERATING -> chatProperties.staleAfter();
            case PROJECT_IMPORT -> importProperties.totalTimeout().plus(IMPORT_LEASE_GRACE);
            case PROJECT_DATA_PURGE, FILE_RESOURCE_CLEANUP, SKILL_STAGING_CLEANUP -> CLEANUP_LEASE;
        };
    }
}
