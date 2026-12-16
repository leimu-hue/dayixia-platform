package com.dayixia.server.config;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.dayixia.server.interceptor.LikeEscapeInterceptor;
import org.apache.ibatis.binding.MapperMethod;
import org.apache.ibatis.builder.StaticSqlSource;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.RowBounds;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * LIKE 统一转义测试：SQL 侧注入标准 ESCAPE 子句，参数侧按同一字符转义并在绑定后还原。
 */
class LikeEscapeInterceptorTest {

    private final LikeEscapeInterceptor interceptor = new LikeEscapeInterceptor();

    @Test
    void injectsEscapeClauseForEveryLikeAndEscapesKeywords() throws Throwable {
        Map<String, Object> params = new HashMap<>();
        params.put("name", "%a_b!c\\d%");
        params.put("email", "%c%%");
        params.put("status", "ENABLED");

        Fixture fixture = bind(
                "SELECT id FROM sys_user WHERE (username LIKE ? OR email LIKE ?) AND status = ?",
                List.of("name", "email", "status"), params);

        assertThat(fixture.boundSql().getSql()).isEqualTo(
                "SELECT id FROM sys_user WHERE (username LIKE ? ESCAPE '!' OR email LIKE ? ESCAPE '!') AND status = ?");
        verify(fixture.connection()).prepareStatement(fixture.boundSql().getSql());
        verify(fixture.statement()).setString(1, "%a!_b!!c\\d%");
        verify(fixture.statement()).setString(2, "%c!%%");
        verify(fixture.statement()).setString(3, "ENABLED");
        assertThat(params).containsEntry("name", "%a_b!c\\d%").containsEntry("email", "%c%%");
    }

    @Test
    void escapesLikePlaceholderBackedByConditionWrapper() throws Throwable {
        QueryWrapper<Object> wrapper = new QueryWrapper<>();
        wrapper.likeRight("username", "a_b%");
        wrapper.getSqlSegment();
        MapperMethod.ParamMap<Object> params = new MapperMethod.ParamMap<>();
        params.put("ew", wrapper);
        String property = "ew.paramNameValuePairs." + wrapper.getParamNameValuePairs().keySet().iterator().next();

        Fixture fixture = bind("SELECT id FROM sys_user WHERE username LIKE ?", List.of(property), params);

        verify(fixture.statement()).setString(1, "a!_b!%%");
        assertThat(wrapper.getParamNameValuePairs()).containsValue("a_b%%");
    }

    @Test
    void keepsOuterWildcardsAssembledByWrapper() throws Throwable {
        Map<String, Object> params = new HashMap<>();
        params.put("keyword", "%abc%");

        Fixture fixture = bind("SELECT id FROM ai_skill WHERE name LIKE ?", List.of("keyword"), params);

        assertThat(fixture.boundSql().getSql())
                .isEqualTo("SELECT id FROM ai_skill WHERE name LIKE ? ESCAPE '!'");
        verify(fixture.statement()).setString(1, "%abc%");
    }

    @Test
    void doesNotDuplicateExistingEscapeClause() throws Throwable {
        String sql = "SELECT id FROM ai_skill WHERE name LIKE ? ESCAPE '!'";
        Map<String, Object> params = new HashMap<>();
        params.put("keyword", "%a_b%");

        Fixture fixture = bind(sql, List.of("keyword"), params);

        assertThat(fixture.boundSql().getSql()).isEqualTo(sql);
        verify(fixture.statement()).setString(1, "%a!_b%");
    }

    @Test
    void leavesHandWrittenEscapeClauseAndItsParameterUntouched() throws Throwable {
        String sql = "SELECT id FROM ai_skill WHERE name LIKE ? ESCAPE '\\'";
        Map<String, Object> params = new HashMap<>();
        params.put("keyword", "%a_b%");

        Fixture fixture = bind(sql, List.of("keyword"), params);

        assertThat(fixture.boundSql().getSql()).isEqualTo(sql);
        verify(fixture.statement()).setString(1, "%a_b%");
    }

    @Test
    void ignoresPlaceholdersAndLikeKeywordsInsideLiteralsAndComments() throws Throwable {
        String sql = "SELECT '?' AS mark, id FROM ai_skill /* like ? */ WHERE name LIKE ? -- like ?";
        Map<String, Object> params = new HashMap<>();
        params.put("keyword", "%a_b%");

        Fixture fixture = bind(sql, List.of("keyword"), params);

        assertThat(fixture.boundSql().getSql()).isEqualTo(
                "SELECT '?' AS mark, id FROM ai_skill /* like ? */ WHERE name LIKE ? ESCAPE '!' -- like ?");
        verify(fixture.statement()).setString(1, "%a!_b%");
    }

    @Test
    void keepsOriginalValueWhenPlaceholderCountDoesNotMatchMappings() throws Throwable {
        Map<String, Object> params = new HashMap<>();
        params.put("keyword", "%a_b%");

        Fixture fixture = bind("SELECT id FROM ai_skill WHERE name LIKE ? AND status = ?",
                List.of("keyword"), params);

        verify(fixture.statement()).setString(1, "%a_b%");
    }

    private Fixture bind(String sql, List<String> properties, Object parameterObject) throws Throwable {
        Configuration configuration = new Configuration();
        configuration.addInterceptor(interceptor);
        List<ParameterMapping> mappings = properties.stream()
                .map(property -> new ParameterMapping.Builder(configuration, property, String.class).build())
                .toList();
        BoundSql boundSql = new BoundSql(configuration, sql, mappings, parameterObject);
        MappedStatement mappedStatement = new MappedStatement.Builder(configuration, "test.select",
                new StaticSqlSource(configuration, sql), SqlCommandType.SELECT).build();
        // 走真实插件链：同时验证两个 @Signature 与 prepare 先于参数绑定的链路
        StatementHandler handler = configuration.newStatementHandler(null, mappedStatement, parameterObject,
                RowBounds.DEFAULT, null, boundSql);
        Connection connection = mock(Connection.class);
        PreparedStatement statement = mock(PreparedStatement.class);
        when(connection.prepareStatement(anyString())).thenReturn(statement);

        handler.prepare(connection, null);
        handler.getParameterHandler().setParameters(statement);
        return new Fixture(boundSql, connection, statement);
    }

    private record Fixture(BoundSql boundSql, Connection connection, PreparedStatement statement) {
    }
}
