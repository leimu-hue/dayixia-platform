package com.dayixia.ai.tool;

import java.lang.reflect.Method;

/**
 * 工具注册表内部条目：工具名到 Bean 与方法的映射，只在本包内使用。
 *
 * @param name            工具名
 * @param group           组键
 * @param requiresSandbox 是否需要沙箱
 * @param bean            工具 Bean
 * @param method          工具方法
 */
record ToolEntry(String name, String group, boolean requiresSandbox, Object bean, Method method) {
}
