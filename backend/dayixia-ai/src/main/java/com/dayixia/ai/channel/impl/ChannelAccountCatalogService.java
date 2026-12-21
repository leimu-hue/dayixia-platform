package com.dayixia.ai.channel.impl;

import com.dayixia.ai.channel.api.ChannelAccountCatalog;
import com.dayixia.ai.channel.api.model.ChannelAccountAvailability;
import com.dayixia.ai.channel.entity.AiChannelAccount;
import com.dayixia.ai.channel.mapper.AiChannelAccountMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 渠道账号运行契约实现：只读取账号主表，不解密凭证、不访问绑定表。
 */
@Service
@RequiredArgsConstructor
public class ChannelAccountCatalogService implements ChannelAccountCatalog {

    private final AiChannelAccountMapper accountMapper;

    @Override
    public ChannelAccountAvailability checkAvailable(Long id) {
        if (id == null) {
            return null;
        }
        return toAvailability(accountMapper.selectActiveById(id));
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
