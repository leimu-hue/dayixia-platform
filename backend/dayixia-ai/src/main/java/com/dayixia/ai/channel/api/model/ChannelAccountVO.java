package com.dayixia.ai.channel.api.model;

import java.util.Map;

/**
 * 渠道账号出参。
 *
 * <p>只返回是否配置凭证，不返回明文、密文或脱敏片段；每行最多返回一个绑定智能体。
 *
 * @param id                   渠道账号 ID
 * @param channelType          渠道类型
 * @param accountKey           账号标识
 * @param displayName          展示名
 * @param status               状态库值：0-停用，1-启用
 * @param sort                 排序值
 * @param builtIn              是否内置账号
 * @param manageable           是否允许管理
 * @param credentialConfigured 是否已配置凭证
 * @param extParams            扩展参数
 * @param bound                是否被智能体绑定
 * @param boundAgentId         绑定的智能体 ID
 * @param boundAgentName       绑定的智能体名称
 * @param createTime           创建时间
 * @param updateTime           更新时间
 */
public record ChannelAccountVO(
        Long id,
        String channelType,
        String accountKey,
        String displayName,
        Integer status,
        Integer sort,
        boolean builtIn,
        boolean manageable,
        boolean credentialConfigured,
        Map<String, Object> extParams,
        boolean bound,
        Long boundAgentId,
        String boundAgentName,
        String createTime,
        String updateTime) {
}
