package com.dayixia.common.i18n;

import com.dayixia.common.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * 国际化消息解析统一入口。
 *
 * <p>业务代码只通过本类读取用户可见文案，不直接注入 {@link MessageSource}。
 * 未命中词条时：错误码回落为枚举名，普通消息键回落为键本身；需要本地兜底文案时使用显式 fallback 方法。
 */
@Component
@RequiredArgsConstructor
public class MessageHelper {

    private final MessageSource messageSource;

    /**
     * 按当前请求语言解析错误码文案。
     *
     * @param code 错误码
     * @param args 消息插值参数
     * @return 本地化文案
     */
    public String get(ErrorCode code, Object... args) {
        return getForLocale(code, LocaleContextHolder.getLocale(), args);
    }

    /**
     * 按指定语言解析错误码文案。
     *
     * @param code   错误码
     * @param locale 语言
     * @param args   消息插值参数
     * @return 本地化文案
     */
    public String getForLocale(ErrorCode code, Locale locale, Object... args) {
        return messageSource.getMessage(code.name(), normalizeArgs(args), code.name(), locale);
    }

    /**
     * 按当前请求语言解析消息键。
     *
     * @param key  消息键，优先使用 {@link MessageKeys} 常量
     * @param args 消息插值参数
     * @return 本地化文案
     */
    public String get(String key, Object... args) {
        return getForLocale(key, LocaleContextHolder.getLocale(), args);
    }

    /**
     * 按指定语言解析消息键。
     *
     * @param key    消息键
     * @param locale 语言
     * @param args   消息插值参数
     * @return 本地化文案
     */
    public String getForLocale(String key, Locale locale, Object... args) {
        return messageSource.getMessage(key, normalizeArgs(args), key, locale);
    }

    /**
     * 按当前请求语言解析消息键，未命中时返回指定兜底文案。
     *
     * @param key      消息键
     * @param fallback 兜底文案
     * @param args     消息插值参数
     * @return 本地化文案或兜底文案
     */
    public String getWithFallback(String key, String fallback, Object... args) {
        return getWithFallbackForLocale(key, fallback, LocaleContextHolder.getLocale(), args);
    }

    /**
     * 按指定语言解析消息键，未命中时返回指定兜底文案。
     *
     * @param key      消息键
     * @param fallback 兜底文案
     * @param locale   语言
     * @param args     消息插值参数
     * @return 本地化文案或兜底文案
     */
    public String getWithFallbackForLocale(String key, String fallback, Locale locale, Object... args) {
        return messageSource.getMessage(key, normalizeArgs(args), fallback, locale);
    }

    /**
     * 按当前请求语言解析本地化文本值对象。
     *
     * @param text 本地化文本
     * @return 本地化文案
     */
    public String get(LocalizedText text) {
        return get(text.key());
    }

    private static Object[] normalizeArgs(Object[] args) {
        return args == null || args.length == 0 ? null : args;
    }
}
