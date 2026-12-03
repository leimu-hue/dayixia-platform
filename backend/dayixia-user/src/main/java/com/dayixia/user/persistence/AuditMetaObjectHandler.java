package com.dayixia.user.persistence;

import java.time.LocalDateTime;

import org.apache.ibatis.reflection.MetaObject;
import org.springframework.stereotype.Component;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.dayixia.common.OperatorProvider;

import lombok.RequiredArgsConstructor;

/**
 * 审计字段自动填充。
 *
 * <p>位于非替换区：只依赖公共操作人契约，不感知任何登录实现细节；
 * 操作人取自 {@link OperatorProvider}，无登录态记 0（系统）。
 */
@Component
@RequiredArgsConstructor
public class AuditMetaObjectHandler implements MetaObjectHandler {

    private final OperatorProvider operatorProvider;

    @Override
    public void insertFill(MetaObject metaObject) {
        LocalDateTime now = LocalDateTime.now();
        Long operatorId = operatorId();
        this.strictInsertFill(metaObject, "createTime", LocalDateTime.class, now);
        this.strictInsertFill(metaObject, "updateTime", LocalDateTime.class, now);
        this.strictInsertFill(metaObject, "createUserId", Long.class, operatorId);
        this.strictInsertFill(metaObject, "updateUserId", Long.class, operatorId);
    }

    @Override
    public void updateFill(MetaObject metaObject) {
        LocalDateTime now = LocalDateTime.now();
        Long operatorId = operatorId();
        // 更新场景必须覆盖旧值（strict 填充只补 null），否则回写实体不会刷新操作人
        this.setFieldValByName("updateTime", now, metaObject);
        this.setFieldValByName("updateUserId", operatorId, metaObject);
    }

    private Long operatorId() {
        // 填充链路不得打断写库：契约实现异常时兜底为系统操作人
        Long userId = operatorProvider.currentUserId();
        return userId == null ? 0L : userId;
    }
}
