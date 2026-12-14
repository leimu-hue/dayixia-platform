package com.dayixia.ai.tool.annotations;

import java.lang.annotation.*;

/**
 * 工具组声明：同一能力的多个工具必须整组挂载。
 *
 * <p>组键只用于整组校验与目录分组，不落库、不出现在接口出入参里。
 * 单工具类没有本注解时，组键默认等于工具名。
 */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface ToolGroup {

    /**
     * 稳定的组键。
     *
     * @return 组键
     */
    String value();
}
