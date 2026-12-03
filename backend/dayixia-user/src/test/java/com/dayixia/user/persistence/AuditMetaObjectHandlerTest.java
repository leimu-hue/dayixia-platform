package com.dayixia.user.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.reflection.MetaObject;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.dayixia.common.OperatorProvider;
import com.dayixia.user.entity.SysUser;

/**
 * 审计字段填充测试（对应测试计划 2.6）。
 */
@ExtendWith(MockitoExtension.class)
class AuditMetaObjectHandlerTest {

    @Mock
    private OperatorProvider operatorProvider;

    private AuditMetaObjectHandler handler;

    @BeforeEach
    void setUp() {
        handler = new AuditMetaObjectHandler(operatorProvider);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), SysUser.class);
    }

    @Test
    void insertFill_recordsOperatorAndTime() {
        when(operatorProvider.currentUserId()).thenReturn(1L);
        SysUser user = new SysUser();

        handler.insertFill(SystemMetaObject.forObject(user));

        assertThat(user.getCreateTime()).isNotNull();
        assertThat(user.getUpdateTime()).isNotNull();
        assertThat(user.getCreateUserId()).isEqualTo(1L);
        assertThat(user.getUpdateUserId()).isEqualTo(1L);
    }

    @Test
    void updateFill_onlyTouchesUpdateFields() {
        when(operatorProvider.currentUserId()).thenReturn(1L);
        SysUser user = new SysUser();
        handler.insertFill(SystemMetaObject.forObject(user));

        when(operatorProvider.currentUserId()).thenReturn(2L);
        handler.updateFill(SystemMetaObject.forObject(user));

        assertThat(user.getUpdateUserId()).isEqualTo(2L);
        assertThat(user.getCreateUserId()).isEqualTo(1L);
    }

    @Test
    void insertFill_withoutLogin_fallsBackToSystemOperator() {
        when(operatorProvider.currentUserId()).thenReturn(0L);
        SysUser user = new SysUser();

        MetaObject metaObject = SystemMetaObject.forObject(user);
        handler.insertFill(metaObject);

        assertThat(user.getCreateUserId()).isZero();
        assertThat(user.getUpdateUserId()).isZero();
    }

    @Test
    void insertFill_nullOperator_fallsBackToSystemOperator() {
        when(operatorProvider.currentUserId()).thenReturn(null);
        SysUser user = new SysUser();

        handler.insertFill(SystemMetaObject.forObject(user));

        assertThat(user.getCreateUserId()).isZero();
        assertThat(user.getUpdateUserId()).isZero();
    }
}
