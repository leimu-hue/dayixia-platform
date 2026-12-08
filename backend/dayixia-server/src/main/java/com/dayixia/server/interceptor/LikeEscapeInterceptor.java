package com.dayixia.server.interceptor;

import org.apache.ibatis.executor.parameter.ParameterHandler;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.plugin.Interceptor;
import org.apache.ibatis.plugin.Intercepts;
import org.apache.ibatis.plugin.Invocation;
import org.apache.ibatis.plugin.Signature;
import org.apache.ibatis.reflection.MetaObject;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.apache.ibatis.session.Configuration;

import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * LIKE 参数统一转义：Mapper 直接 {@code like / likeRight / likeLeft} 绑定用户原始关键字，
 * 由本拦截器在参数绑定前补上转义，业务代码不再手写 {@code replace}。
 *
 * <p>转义规则：{@code %}、{@code _}、{@code \} 前加反斜杠，两侧的 {@code %} 保留为通配符（框架补的）。
 * SQL 不写 {@code ESCAPE}，依赖 MySQL 默认的 {@code \} 转义字符；若将来开启
 * {@code NO_BACKSLASH_ESCAPES}，需要改成显式 {@code ESCAPE}。
 *
 * <p>两个实现约束：
 * <ul>
 *     <li>只识别 {@code LIKE ?} 这类参数化写法，{@code LIKE CONCAT(...)} 不处理；</li>
 *     <li>绑定期临时改写参数值、绑定后立即还原：分页的 count / page 两次执行共用同一个条件构造器，
 *     不还原会把同一个关键字转义两遍。</li>
 * </ul>
 *
 * <p>已知边界：前缀/后缀查询的关键字若以 {@code %} 开头（或结尾），会被当成通配符而不是字面量；
 * 这与改造前 user / 模型模块的行为一致，属于接受的取舍。
 */
@Intercepts(@Signature(type = ParameterHandler.class, method = "setParameters", args = PreparedStatement.class))
public class LikeEscapeInterceptor implements Interceptor {

    private static final Pattern LIKE_PLACEHOLDER = Pattern.compile("(?i)(?<![\\w`])like\\s+\\?");

    private static List<Integer> likeOrdinals(String sql) {
        Matcher matcher = LIKE_PLACEHOLDER.matcher(sql);
        List<Integer> ordinals = new ArrayList<>();
        while (matcher.find()) {
            ordinals.add(countPlaceholders(sql, matcher.end()) - 1);
        }
        return ordinals;
    }

    private static boolean samePlaceholderCount(String sql, int mappingSize) {
        return countPlaceholders(sql, sql.length()) == mappingSize;
    }

    private static int countPlaceholders(String sql, int end) {
        int count = 0;
        for (int i = 0; i < end; i++) {
            if (sql.charAt(i) == '?') {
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
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    @Override
    public Object intercept(Invocation invocation) throws Throwable {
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
