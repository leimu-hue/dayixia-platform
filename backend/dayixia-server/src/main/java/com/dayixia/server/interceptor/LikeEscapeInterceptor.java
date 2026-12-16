package com.dayixia.server.interceptor;

import org.apache.ibatis.executor.parameter.ParameterHandler;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.plugin.Interceptor;
import org.apache.ibatis.plugin.Intercepts;
import org.apache.ibatis.plugin.Invocation;
import org.apache.ibatis.plugin.Signature;
import org.apache.ibatis.reflection.MetaObject;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.apache.ibatis.session.Configuration;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * LIKE 查询统一转义：Mapper 直接 {@code like / likeRight / likeLeft} 绑定用户原始关键字，
 * 由本拦截器在 SQL 侧为每个 {@code LIKE ?} 追加标准 {@code ESCAPE '!'} 子句，在参数绑定前
 * 用同一字符补上转义。
 *
 * <p>{@code ESCAPE} 是 SQL 标准语法，转义字符 {@code !} 以单字符字面量显式声明：
 * MySQL、PostgreSQL、Oracle、SQL Server 等按同一语义处理
 * （受 {@code NO_BACKSLASH_ESCAPES} 影响），也不依赖各库对字符串字面量里反斜杠的解释差异。
 * 转义规则：{@code %}、{@code _}、{@code !} 前加 {@code !}；两侧的 {@code %} 保留为通配符（框架补的）；
 * {@code \} 按普通字面量处理。
 *
 * <p>两个拦截点必须同时注册：{@code StatementHandler#prepare} 先改写 SQL，
 * {@code ParameterHandler#setParameters} 再按 {@code LIKE ? ESCAPE '!'} 定位参数并临时改写值。
 * 分页的 count / page 各自新建 BoundSql，改写是幂等的；参数绑定后立即还原，避免同一条件构造器
 * 的关键字被转义两遍。
 *
 * <p>实现约束：
 * <ul>
 *     <li>只识别 {@code LIKE ?} 这类参数化写法，{@code LIKE CONCAT(...)} 不处理；已有 ESCAPE 子句不重复注入；</li>
 *     <li>SQL 里没有 {@code ESCAPE '!'} 的 LIKE 参数保持原样，避免与手写 ESCAPE 的语义冲突；</li>
 *     <li>占位符数量与参数映射对不上时按原样绑定，避免把值改到错误的位置。</li>
 * </ul>
 *
 * <p>已知边界：前缀/后缀查询的关键字若以 {@code %} 开头（或结尾），会被当成通配符而不是字面量；
 * 这与改造前 user / 模型模块的行为一致，属于接受的取舍。
 */
@Intercepts({
        @Signature(type = StatementHandler.class, method = "prepare", args = {Connection.class, Integer.class}),
        @Signature(type = ParameterHandler.class, method = "setParameters", args = {PreparedStatement.class})
})
public class LikeEscapeInterceptor implements Interceptor {

    private static final String ESCAPE_CHAR = "!";
    private static final String ESCAPE_CLAUSE = " ESCAPE '" + ESCAPE_CHAR + "'";
    private static final Pattern LIKE_PLACEHOLDER = Pattern.compile("(?i)(?<![\\w`])like\\s+\\?");
    private static final Pattern EXISTING_ESCAPE = Pattern.compile("(?i)\\s+escape\\b");
    private static final Pattern INJECTED_ESCAPE = Pattern.compile(
            "(?i)\\s+escape\\s+'" + ESCAPE_CHAR + "'");

    /**
     * 屏蔽字符串字面量、引用标识符与注释，保持长度和字符位置不变。
     */
    private static String maskLiteralsAndComments(String sql) {
        StringBuilder masked = new StringBuilder(sql.length());
        int index = 0;
        int length = sql.length();
        while (index < length) {
            char current = sql.charAt(index);
            if (current == '\'' || current == '"' || current == '`') {
                masked.append(' ');
                index++;
                while (index < length) {
                    char ch = sql.charAt(index);
                    if (ch == '\\' && current != '`' && index + 1 < length) {
                        masked.append(' ').append(' ');
                        index += 2;
                    } else if (ch == current) {
                        if (index + 1 < length && sql.charAt(index + 1) == current) {
                            masked.append(' ').append(' ');
                            index += 2;
                        } else {
                            masked.append(' ');
                            index++;
                            break;
                        }
                    } else {
                        masked.append(ch == '\n' ? '\n' : ' ');
                        index++;
                    }
                }
            } else if (current == '-' && index + 1 < length && sql.charAt(index + 1) == '-') {
                while (index < length && sql.charAt(index) != '\n') {
                    masked.append(' ');
                    index++;
                }
            } else if (current == '/' && index + 1 < length && sql.charAt(index + 1) == '*') {
                masked.append(' ').append(' ');
                index += 2;
                while (index < length) {
                    if (sql.charAt(index) == '*' && index + 1 < length && sql.charAt(index + 1) == '/') {
                        masked.append(' ').append(' ');
                        index += 2;
                        break;
                    }
                    masked.append(sql.charAt(index) == '\n' ? '\n' : ' ');
                    index++;
                }
            } else {
                masked.append(current);
                index++;
            }
        }
        return masked.toString();
    }

    private static void addEscapeClauses(BoundSql boundSql) {
        String sql = boundSql.getSql();
        String masked = maskLiteralsAndComments(sql);
        StringBuilder rewritten = new StringBuilder(sql);
        Matcher matcher = LIKE_PLACEHOLDER.matcher(masked);
        int shift = 0;
        while (matcher.find()) {
            if (EXISTING_ESCAPE.matcher(sql).region(matcher.end(), sql.length()).lookingAt()) {
                continue;
            }
            rewritten.insert(matcher.end() + shift, ESCAPE_CLAUSE);
            shift += ESCAPE_CLAUSE.length();
        }
        if (shift > 0) {
            // BoundSql#sql 没有 setter；MyBatis Reflector 支持通过字段反射改写
            SystemMetaObject.forObject(boundSql).setValue("sql", rewritten.toString());
        }
    }

    private static List<Integer> likeOrdinals(String sql) {
        String masked = maskLiteralsAndComments(sql);
        Matcher matcher = LIKE_PLACEHOLDER.matcher(masked);
        List<Integer> ordinals = new ArrayList<>();
        while (matcher.find()) {
            if (!INJECTED_ESCAPE.matcher(sql).region(matcher.end(), sql.length()).lookingAt()) {
                continue;
            }
            ordinals.add(countPlaceholders(masked, matcher.end()) - 1);
        }
        return ordinals;
    }

    private static boolean samePlaceholderCount(String sql, int mappingSize) {
        String masked = maskLiteralsAndComments(sql);
        return countPlaceholders(masked, masked.length()) == mappingSize;
    }

    private static int countPlaceholders(String maskedSql, int end) {
        int count = 0;
        for (int i = 0; i < end; i++) {
            if (maskedSql.charAt(i) == '?') {
                count++;
            }
        }
        return count;
    }

    private static String escape(String pattern) {
        int from = pattern.startsWith("%") ? 1 : 0;
        int to = pattern.endsWith("%") && pattern.length() > from ? pattern.length() - 1 : pattern.length();
        return pattern.substring(0, from) + escapeInner(pattern.substring(from, to)) + pattern.substring(to);
    }

    private static String escapeInner(String value) {
        return value.replace(ESCAPE_CHAR, ESCAPE_CHAR + ESCAPE_CHAR)
                .replace("%", ESCAPE_CHAR + "%")
                .replace("_", ESCAPE_CHAR + "_");
    }

    @Override
    public Object intercept(Invocation invocation) throws Throwable {
        if (invocation.getTarget() instanceof StatementHandler statementHandler) {
            addEscapeClauses(statementHandler.getBoundSql());
            return invocation.proceed();
        }
        if (!(invocation.getTarget() instanceof ParameterHandler)) {
            return invocation.proceed();
        }
        MetaObject handlerMeta = SystemMetaObject.forObject(invocation.getTarget());
        BoundSql boundSql = (BoundSql) handlerMeta.getValue("boundSql");
        Object parameterObject = handlerMeta.getValue("parameterObject");
        if (parameterObject == null) {
            return invocation.proceed();
        }
        String sql = boundSql.getSql();
        List<ParameterMapping> mappings = boundSql.getParameterMappings();
        if (!samePlaceholderCount(sql, mappings.size())) {
            // 占位符与参数映射对不上时按原样绑定，避免把值改到错误的位置
            return invocation.proceed();
        }
        Configuration configuration = (Configuration) handlerMeta.getValue("configuration");
        MetaObject parameterMeta = configuration.newMetaObject(parameterObject);
        List<Runnable> restores = new ArrayList<>();
        Set<String> bound = new HashSet<>();
        for (int ordinal : likeOrdinals(sql)) {
            ParameterMapping mapping = mappings.get(ordinal);
            String property = mapping.getProperty();
            if (!bound.add(property)) {
                // 同一个参数在 SQL 里出现多次（如 apply 的 {0} 复用），只转换一次
                continue;
            }
            Object value = parameterMeta.getValue(property);
            if (value instanceof String pattern) {
                String escaped = escape(pattern);
                if (!escaped.equals(pattern)) {
                    parameterMeta.setValue(property, escaped);
                    restores.add(() -> parameterMeta.setValue(property, pattern));
                }
            }
        }
        try {
            return invocation.proceed();
        } finally {
            restores.forEach(Runnable::run);
        }
    }
}
