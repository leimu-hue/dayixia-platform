package com.dayixia.ai.channel.impl;

import com.dayixia.ai.channel.api.ChannelAccessPolicy;
import com.dayixia.ai.channel.api.enums.ChannelType;
import com.dayixia.ai.channel.api.model.ChannelAccessIdentity;
import com.dayixia.ai.channel.api.model.ChannelAccessibleAccount;
import com.dayixia.ai.channel.api.model.ChannelAccountAvailability;
import com.dayixia.ai.channel.entity.AiChannelAccount;
import com.dayixia.ai.channel.mapper.AiChannelAccountMapper;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 内置身份渠道策略：普通用户仅可使用平台内置渠道，管理员可使用全部已启用渠道。
 *
 * <p>后续改为界面配置时替换本实现或数据源即可，项目、会话与对话编排调用方不变。
 */
@Service
@RequiredArgsConstructor
public class DefaultChannelAccessPolicy implements ChannelAccessPolicy {

    /** 与用户模块管理员角色编码保持一致。 */
    public static final String ADMIN_ROLE_CODE = "admin";
    private static final String PLATFORM_ACCOUNT_KEY = "platform-default";

    private final AiChannelAccountMapper accountMapper;

    @Override
    public List<ChannelAccessibleAccount> listAccessible(ChannelAccessIdentity identity) {
        requireIdentity(identity);
        boolean admin = isAdmin(identity);
        return accountMapper.selectEnabledAccessSummaries().stream()
                .filter(account -> admin || isPlatformAccount(account))
                .map(account -> new ChannelAccessibleAccount(
                        account.getId(),
                        account.getChannelType() == null ? null : account.getChannelType().code(),
                        account.getAccountKey(),
                        account.getDisplayName(),
                        isPlatformAccount(account)))
                .toList();
    }

    @Override
    public ChannelAccountAvailability requireAccessible(ChannelAccessIdentity identity, Long channelAccountId) {
        requireIdentity(identity);
        if (channelAccountId == null || channelAccountId <= 0) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "channelAccountId");
        }
        AiChannelAccount account = accountMapper.selectActiveById(channelAccountId);
        if (account == null) {
            throw new BusinessException(ErrorCode.CHANNEL_ACCOUNT_NOT_FOUND, channelAccountId);
        }
        if (!account.isEnabled() || (!isAdmin(identity) && !isPlatformAccount(account))) {
            throw new BusinessException(ErrorCode.CHANNEL_ACCOUNT_NOT_AVAILABLE, channelAccountId);
        }
        return new ChannelAccountAvailability(
                account.getId(),
                account.getChannelType() == null ? null : account.getChannelType().code(),
                account.getAccountKey(),
                account.getDisplayName(),
                account.getStatus() == null ? null : account.getStatus().code(),
                true);
    }

    private void requireIdentity(ChannelAccessIdentity identity) {
        if (identity == null || identity.subjectId() == null || identity.subjectId() <= 0) {
            throw new BusinessException(ErrorCode.NOT_LOGGED_IN);
        }
    }

    private boolean isAdmin(ChannelAccessIdentity identity) {
        return identity.roleCodes().contains(ADMIN_ROLE_CODE);
    }

    private boolean isPlatformAccount(AiChannelAccount account) {
        return account.getChannelType() == ChannelType.PLATFORM
                && PLATFORM_ACCOUNT_KEY.equals(account.getAccountKey());
    }
}
