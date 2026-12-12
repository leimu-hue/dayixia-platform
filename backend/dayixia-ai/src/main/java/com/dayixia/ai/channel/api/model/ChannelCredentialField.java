package com.dayixia.ai.channel.api.model;

/**
 * 渠道凭证字段定义。
 *
 * <p>字段由渠道类型描述符声明，用于表单渲染与服务端校验；不写入数据库。
 *
 * @param key       字段 key
 * @param label     字段展示名
 * @param required  是否必填
 * @param maxLength 值最大长度
 */
public record ChannelCredentialField(
        String key,
        String label,
        boolean required,
        int maxLength) {
}
