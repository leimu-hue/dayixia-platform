package com.dayixia.ai.channel.api.model;

import com.dayixia.common.i18n.LocalizedText;

import java.util.List;

/**
 * 渠道类型描述符。
 *
 * <p>类型编码、是否内置、是否可管理与校验规则都由代码声明；新增渠道类型只扩展描述符，
 * 表结构与接口形状不变。
 *
 * @param type               类型编码，大写
 * @param displayName        类型展示名消息键；序列化时按请求语言解析
 * @param builtIn            是否内置类型
 * @param manageable         是否允许管理端创建 / 编辑 / 删除
 * @param credentialRequired 是否必须配置凭证
 * @param accountKeyPattern  账号标识正则
 * @param credentialFields   凭证字段定义；无凭证时为空列表
 */
public record ChannelTypeDescriptor(
        String type,
        LocalizedText displayName,
        boolean builtIn,
        boolean manageable,
        boolean credentialRequired,
        String accountKeyPattern,
        List<ChannelCredentialField> credentialFields) {
}
