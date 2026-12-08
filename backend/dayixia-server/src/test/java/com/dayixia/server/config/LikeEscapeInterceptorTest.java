package com.dayixia.server.config;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.dayixia.server.interceptor.LikeEscapeInterceptor;
import org.apache.ibatis.binding.MapperMethod;
import org.apache.ibatis.builder.StaticSqlSource;
import org.apache.ibatis.executor.parameter.ParameterHandler;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.plugin.Invocation;
import org.apache.ibatis.scripting.defaults.DefaultParameterHandler;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;

import java.sql.PreparedStatement;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * LIKE 参数统一转义测试：只转义 LIKE 位置的参数，绑定后还原原始值。
 */
class LikeEscapeInterceptorTest {

    @Test
    void escapesLikePlaceholdersAndRestoresOriginalValue() throws Throwable {
        Map<String, Object> params = new HashMap<>();
        params.put("name", "%a_b%");
        params.put("email", "%c%%");
        params.put("status", "ENABLED");

        PreparedStatement statement = bind(
                "SELECT id FROM sys_user WHERE (username LIKE ? OR email LIKE ?) AND status = ?",
                List.of("name", "email", "status"), params);

        verify(statement).setString(1, "%a\\_b%");
        verify(statement).setString(2, "%c\\%%");
        verify(statement).setString(3, "ENABLED");
        assertThat(params).containsEntry("name", "%a_b%").containsEntry("email", "%c%%");
    }

    @Test
    void escapesLikePlaceholderBackedByConditionWrapper() throws Throwable {
        QueryWrapper<Object> wrapper = new QueryWrapper<>();
        wrapper.likeRight("username", "a_b%");
        wrapper.getSqlSegment();
        MapperMethod.ParamMap<Object> params = new MapperMethod.ParamMap<>();
        params.put("ew", wrapper);

        PreparedStatement statement = bind(
                "SELECT id FROM sys_user WHERE username LIKE ?",
                List.of("ew.paramNameValuePairs." + wrapper.getParamNameValuePairs().keySet().iterator().next()),
                params);

        verify(statement).setString(1, "a\\_b\\%%");
        assertThat(wrapper.getParamNameValuePairs()).containsValue("a_b%%");
    }

    @Test
    void keepsOuterWildcardsAssembledByWrapper() throws Throwable {
        Map<String, Object> params = new HashMap<>();
        params.put("keyword", "%abc%");

        PreparedStatement statement = bind("SELECT id FROM ai_skill WHERE name LIKE ?",
                List.of("keyword"), params);

        verify(statement).setString(1, "%abc%");
    }

    private static PreparedStatement bind(String sql, List<String> properties, Object parameterObject)
            throws Throwable {
        Configuration configuration = new Configuration();
        List<ParameterMapping> mappings = properties.stream()
                .map(property -> new ParameterMapping.Builder(configuration, property, String.class).build())
                .toList();
        BoundSql boundSql = new BoundSql(configuration, sql, mappings, parameterObject);
        MappedStatement statement = new MappedStatement.Builder(configuration, "test.select",
                new StaticSqlSource(configuration, sql), SqlCommandType.SELECT).build();
        PreparedStatement preparedStatement = mock(PreparedStatement.class);
        new LikeEscapeInterceptor().intercept(new Invocation(
                new DefaultParameterHandler(statement, parameterObject, boundSql),
                ParameterHandler.class.getMethod("setParameters", PreparedStatement.class),
                new Object[]{preparedStatement}));
        return preparedStatement;
    }
}
