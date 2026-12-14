package com.dayixia.ai.tool.support;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.google.re2j.Pattern;
import com.google.re2j.PatternSyntaxException;

/**
 * 正则支撑：RE2/J 线性时间匹配，模式长度受限，不降级到 JDK 正则。
 *
 * <p>RE2/J 不支持回溯引用、环视等语法，编译失败统一按搜索模式非法返回。
 */
public final class RegexSupport {

    private RegexSupport() {
    }

    /**
     * 编译搜索正则。
     *
     * @param pattern   正则文本
     * @param maxLength 模式最大长度
     * @return 已编译正则
     * @throws BusinessException 模式为空、超长或语法不受支持
     */
    public static Pattern compile(String pattern, int maxLength) {
        if (pattern == null) {
            throw invalid();
        }
        String trimmed = pattern.trim();
        if (trimmed.isEmpty() || trimmed.length() > maxLength) {
            throw invalid();
        }
        try {
            return Pattern.compile(trimmed);
        } catch (PatternSyntaxException e) {
            throw new BusinessException(ErrorCode.AGENT_TOOL_PATTERN_INVALID, e);
        }
    }

    private static BusinessException invalid() {
        return new BusinessException(ErrorCode.AGENT_TOOL_PATTERN_INVALID);
    }
}
