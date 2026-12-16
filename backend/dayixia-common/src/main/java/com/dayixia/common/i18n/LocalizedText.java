package com.dayixia.common.i18n;

/**
 * 本地化文本值对象：承载国际化消息键，由服务端响应序列化时按请求语言解析为展示文案。
 *
 * <p>只用于系统内置、需要翻译的固定文案；用户输入的业务名称等动态文本不要使用本类型。
 * 业务层构造时只传消息键，不自行调用消息源翻译，避免每个接口重复处理。
 *
 * @param key 国际化消息键，不能为空或空白
 */
public record LocalizedText(String key) {

    public LocalizedText {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("Localized text key must not be blank");
        }
    }

    /**
     * 创建本地化文本。
     *
     * @param key 国际化消息键
     * @return 本地化文本
     */
    public static LocalizedText of(String key) {
        return new LocalizedText(key);
    }
}
