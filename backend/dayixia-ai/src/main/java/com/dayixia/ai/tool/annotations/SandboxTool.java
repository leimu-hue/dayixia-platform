package com.dayixia.ai.tool.annotations;

import java.lang.annotation.*;

/**
 * 标记工具类需要沙箱执行环境。
 *
 * <p>只是元数据：目录接口据此返回 {@code requiresSandbox}，写入校验与装配据此拒绝；
 * 本期没有沙箱运行时，此类工具不可挂载、不装配。
 */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface SandboxTool {
}
