package com.dayixia.ai.channel.impl;

import com.dayixia.ai.channel.api.ChannelAccountCatalog;
import com.dayixia.ai.channel.api.model.ChannelAccountAvailability;
import com.dayixia.ai.channel.entity.AiChannelAccount;
import com.dayixia.ai.channel.mapper.AiChannelAccountMapper;
import com.dayixia.ai.channel.api.enums.ChannelType;
import com.dayixia.ai.channel.support.ChannelTypeCatalog;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 渠道账号运行契约实现：只读取账号主表，不解密凭证、不访问绑定表。
 */
@Service
@RequiredArgsConstructor
public class ChannelAccountCatalogService implements ChannelAccountCatalog {

    private final AiChannelAccountMapper accountMapper;
    private final ChannelTypeCatalog typeCatalog;

    @Override
    public ChannelAccountAvailability checkAvailable(Long id) {
        if (id == null) {
            return null;
        }
        return toAvailability(accountMapper.selectActiveById(id));
    }

    @Override
    public ChannelAccountAvailability checkAvailable(String channelType, String accountKey) {
        String normalizedType = typeCatalog.normalize(channelType);
        String normalizedKey = accountKey == null ? "" : accountKey.trim();
        ChannelType type = ChannelType.ofCode(normalizedType);
        if (type == null || normalizedKey.isEmpty()) {
            return null;
        }
        return toAvailability(accountMapper.selectActiveByTypeAndKey(type, normalizedKey));
    }

    @Override
    public void lockForReference(Long id) {
        if (id != null) {
            accountMapper.lockById(id);
        }
    }

    private ChannelAccountAvailability toAvailability(AiChannelAccount account) {
        if (account == null) {
            return null;
        }
        return new ChannelAccountAvailability(
                account.getId(),
                account.getChannelType() == null ? null : account.getChannelType().code(),
                account.getAccountKey(),
                account.getDisplayName(),
                account.getStatus() == null ? null : account.getStatus().code(),
                account.isEnabled());
    }
}
