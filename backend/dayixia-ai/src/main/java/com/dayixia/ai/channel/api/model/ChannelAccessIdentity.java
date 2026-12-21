package com.dayixia.ai.channel.api.model;

import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 渠道身份快照：由组合根按当前登录主体构造，不包含凭证类字段。
 *
 * @param subjectId 主体用户 ID
 * @param roleCodes 平台角色编码集合
 */
public record ChannelAccessIdentity(Long subjectId, Set<String> roleCodes) {

    public ChannelAccessIdentity {
        roleCodes = roleCodes == null
                ? Set.of()
                : roleCodes.stream()
                        .filter(Objects::nonNull)
                        .collect(Collectors.toUnmodifiableSet());
    }
}
