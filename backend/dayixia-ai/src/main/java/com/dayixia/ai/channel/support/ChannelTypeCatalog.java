package com.dayixia.ai.channel.support;

import com.dayixia.ai.channel.api.enums.ChannelType;
import com.dayixia.ai.channel.api.model.ChannelCredentialField;
import com.dayixia.ai.channel.api.model.ChannelTypeDescriptor;
import com.dayixia.common.i18n.LocalizedText;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Pattern;

/**
 * 渠道类型目录：登记支持的类型、内置标记、账号标识规则与凭证字段。
 *
 * <p>描述符只在构造期登记，顺序固定；新增渠道类型只改这里，不改表结构与接口形状。
 * 描述符的展示名保存为本地化文本消息键，由服务端响应序列化时按请求语言解析，不在代码内硬编码文案。
 */
@Component
public class ChannelTypeCatalog {

    private static final int MAX_TYPE_LENGTH = 32;

    private final Map<String, ChannelTypeDescriptor> descriptors;

    public ChannelTypeCatalog() {
        Map<String, ChannelTypeDescriptor> registered = new LinkedHashMap<>();
        register(registered, new ChannelTypeDescriptor(
                ChannelType.PLATFORM.name(),
                LocalizedText.of(ChannelType.PLATFORM.messageKey()),
                true,
                false,
                false,
                "^platform-default$",
                List.of()));
        register(registered, new ChannelTypeDescriptor(
                ChannelType.QQ.name(),
                LocalizedText.of(ChannelType.QQ.messageKey()),
                false,
                true,
                true,
                "^[A-Za-z0-9_.:-]{1,128}$",
                List.of(
                        new ChannelCredentialField("appId", "App ID", true, 128),
                        new ChannelCredentialField("appSecret", "App Secret", true, 2048),
                        new ChannelCredentialField("token", "Token", false, 2048))));
        this.descriptors = Collections.unmodifiableMap(registered);
    }

    /**
     * 返回全部类型描述符，顺序固定。
     *
     * @return 不可变类型列表
     */
    public List<ChannelTypeDescriptor> list() {
        return List.copyOf(descriptors.values());
    }

    /**
     * 按类型编码查找描述符；去空白并转大写后匹配。
     *
     * @param type 类型编码
     * @return 描述符；未登记返回空
     */
    public Optional<ChannelTypeDescriptor> find(String type) {
        String normalized = normalize(type);
        if (normalized.isEmpty()) {
            return Optional.empty();
        }
        return Optional.ofNullable(descriptors.get(normalized));
    }

    /**
     * 归一化类型编码：去空白并转大写。
     *
     * @param type 类型编码
     * @return 归一化编码；空白返回空串
     */
    public String normalize(String type) {
        return type == null ? "" : type.trim().toUpperCase(Locale.ROOT);
    }

    private void register(Map<String, ChannelTypeDescriptor> registered, ChannelTypeDescriptor descriptor) {
        if (descriptor.type() == null || descriptor.type().length() > MAX_TYPE_LENGTH) {
            throw new IllegalStateException("Invalid channel type descriptor: " + descriptor);
        }
        try {
            Pattern.compile(descriptor.accountKeyPattern());
        } catch (RuntimeException e) {
            throw new IllegalStateException("Invalid account key pattern for channel type " + descriptor.type(), e);
        }
        registered.put(descriptor.type(), descriptor);
    }
}
