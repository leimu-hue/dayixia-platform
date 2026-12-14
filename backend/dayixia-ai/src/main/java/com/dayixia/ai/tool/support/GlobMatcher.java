package com.dayixia.ai.tool.support;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;

import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * 文件匹配模式：支持 {@code *}、{@code ?}、{@code **} 与 {@code [abc]} / {@code [!abc]}。
 *
 * <p>匹配对象是相对路径，统一使用 {@code /} 分隔且区分大小写。
 */
public final class GlobMatcher {

    private static final int MAX_GLOB_LENGTH = 255;

    private GlobMatcher() {
    }

    /**
     * 编译 glob 为相对路径匹配器。
     *
     * @param glob 匹配模式
     * @return 相对路径匹配器
     * @throws BusinessException 模式为空、超长、含反斜杠或语法非法
     */
    public static Pattern compile(String glob) {
        if (glob == null) {
            throw invalid();
        }
        String trimmed = glob.trim();
        if (trimmed.isEmpty() || trimmed.length() > MAX_GLOB_LENGTH
                || trimmed.indexOf('\\') >= 0 || trimmed.indexOf('\0') >= 0) {
            throw invalid();
        }
        String regex = toRegex(trimmed);
        try {
            return Pattern.compile(regex);
        } catch (PatternSyntaxException e) {
            throw new BusinessException(ErrorCode.AGENT_TOOL_GLOB_INVALID, e);
        }
    }

    private static String toRegex(String glob) {
        StringBuilder regex = new StringBuilder("^");
        int index = 0;
        while (index < glob.length()) {
            char current = glob.charAt(index);
            switch (current) {
                case '*' -> {
                    if (index + 1 < glob.length() && glob.charAt(index + 1) == '*') {
                        regex.append(".*");
                        index++;
                    } else {
                        regex.append("[^/]*");
                    }
                }
                case '?' -> regex.append("[^/]");
                case '[' -> index = appendCharClass(glob, index, regex);
                default -> regex.append(Pattern.quote(String.valueOf(current)));
            }
            index++;
        }
        return regex.append('$').toString();
    }

    private static int appendCharClass(String glob, int start, StringBuilder regex) {
        int cursor = start + 1;
        boolean negate = false;
        if (cursor < glob.length() && glob.charAt(cursor) == '!') {
            negate = true;
            cursor++;
        }
        int end = glob.indexOf(']', cursor);
        if (end < 0 || end == cursor) {
            throw invalid();
        }
        regex.append('[');
        if (negate) {
            regex.append('^');
        }
        for (int i = cursor; i < end; i++) {
            char value = glob.charAt(i);
            if (value == '\\' || value == ']' || value == '[' || value == '^') {
                regex.append('\\');
            }
            regex.append(value);
        }
        regex.append(']');
        return end;
    }

    private static BusinessException invalid() {
        return new BusinessException(ErrorCode.AGENT_TOOL_GLOB_INVALID);
    }
}
