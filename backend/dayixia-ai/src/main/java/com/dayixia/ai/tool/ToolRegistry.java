package com.dayixia.ai.tool;

import com.dayixia.ai.runtime.config.ChatProperties;
import com.dayixia.ai.tool.annotations.SandboxTool;
import com.dayixia.ai.tool.annotations.ToolGroup;
import com.dayixia.ai.tool.config.ToolProperties;
import com.dayixia.ai.tool.config.ToolTimeout;
import com.dayixia.ai.tool.support.ToolRunner;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.common.i18n.MessageHelper;
import com.dayixia.common.i18n.MessageKeys;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.TypeFilter;
import org.springframework.stereotype.Component;
import org.springframework.util.ClassUtils;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;

/**
 * 工具注册表：启动期扫描固定包内的 {@code @Tool} 方法，构建工具目录与工具组。
 *
 * <p>包即白名单，{@code @Tool#name} 即稳定工具名；组是挂载最小单位，组内必须整组选择。
 * 注册表构建后不再变化，运行期只查 Map，不反射构造、不 new 工具对象。
 * 工具与组说明按请求语言解析，不在启动期固化。
 */
@Slf4j
@Component
public class ToolRegistry {

    private static final String DEFAULT_BASE_PACKAGE = "com.dayixia.ai.tool";

    private final List<ToolGroupInfo> groups;
    private final Map<String, ToolEntry> entries;
    private final Map<String, List<String>> groupTools;
    private final MessageHelper messageHelper;
    private final ToolProperties toolProperties;
    private final ChatProperties chatProperties;

    @Autowired
    public ToolRegistry(ApplicationContext applicationContext, MessageHelper messageHelper,
                        ToolProperties toolProperties, ChatProperties chatProperties) {
        this(applicationContext, messageHelper, toolProperties, chatProperties, DEFAULT_BASE_PACKAGE);
    }

    /**
     * 构建注册表；测试可指向夹具包。
     *
     * @param applicationContext Spring 容器
     * @param messageHelper      工具与组说明的国际化解析入口
     * @param basePackage        扫描基准包
     */
    public ToolRegistry(ApplicationContext applicationContext, MessageHelper messageHelper, String basePackage) {
        this(applicationContext, messageHelper, ToolProperties.defaults(), ChatProperties.defaults(), basePackage);
    }

    /**
     * 构建注册表；测试可指定夹具包与超时 / 截断配置。
     *
     * @param applicationContext Spring 容器
     * @param messageHelper      工具与组说明的国际化解析入口
     * @param toolProperties     工具超时配置
     * @param chatProperties     对话运行时配置
     * @param basePackage        扫描基准包
     */
    public ToolRegistry(ApplicationContext applicationContext, MessageHelper messageHelper,
                        ToolProperties toolProperties, ChatProperties chatProperties, String basePackage) {
        BuiltRegistry built = build(applicationContext, basePackage);
        this.groups = built.groups();
        this.entries = built.entries();
        this.groupTools = built.groupTools();
        this.messageHelper = messageHelper;
        this.toolProperties = toolProperties;
        this.chatProperties = chatProperties;
        log.info("Tool registry initialized groups={} tools={}", groups.size(), entries.size());
    }

    private static TypeFilter acceptAll() {
        return (metadataReader, metadataReaderFactory) -> true;
    }

    private static Class<?> resolveClass(String className) {
        try {
            return ClassUtils.forName(Objects.requireNonNull(className), ToolRegistry.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError e) {
            throw new IllegalStateException("Failed to load tool class: " + className, e);
        }
    }

    private static List<Method> toolMethods(Class<?> type) {
        List<Method> methods = new ArrayList<>();
        for (Method method : type.getDeclaredMethods()) {
            if (Modifier.isPublic(method.getModifiers()) && method.isAnnotationPresent(Tool.class)) {
                methods.add(method);
            }
        }
        methods.sort(Comparator.comparing(Method::getName));
        return methods;
    }

    private static Object resolveBean(ApplicationContext applicationContext, Class<?> type) {
        try {
            return applicationContext.getBean(type);
        } catch (RuntimeException e) {
            throw new IllegalStateException("Tool class must be a Spring bean: " + type.getName(), e);
        }
    }

    private static String resolveGroup(Class<?> type, List<Method> toolMethods) {
        ToolGroup declared = type.getAnnotation(ToolGroup.class);
        if (declared != null) {
            String group = declared.value().trim();
            if (group.isEmpty()) {
                throw new IllegalStateException("Tool group must not be empty: " + type.getName());
            }
            return group;
        }
        if (toolMethods.size() > 1) {
            throw new IllegalStateException("Tool class with multiple @Tool methods must declare @ToolGroup: "
                    + type.getName());
        }
        return toolMethods.getFirst().getAnnotation(Tool.class).name().trim();
    }

    /**
     * 工具目录：按组名升序，组内按工具名升序；说明按当前请求语言解析。
     *
     * @return 不可变目录
     */
    public List<ToolGroupInfo> listGroups() {
        List<ToolGroupInfo> localized = new ArrayList<>(groups.size());
        for (ToolGroupInfo group : groups) {
            List<ToolInfo> tools = new ArrayList<>(group.tools().size());
            for (ToolInfo tool : group.tools()) {
                tools.add(new ToolInfo(tool.name(),
                        resolveMessage(MessageKeys.toolDescription(tool.name()), tool.description()),
                        tool.requiresSandbox()));
            }
            localized.add(new ToolGroupInfo(group.group(),
                    resolveMessage(MessageKeys.toolGroupDescription(group.group()), group.description()),
                    group.requiresSandbox(), List.copyOf(tools)));
        }
        return List.copyOf(localized);
    }

    /**
     * 运行侧过滤：去重、保持挂载顺序、丢弃未知项。
     *
     * @param names 挂载工具名
     * @return 已知工具名
     */
    public List<String> findKnown(Collection<String> names) {
        if (names == null || names.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<String> known = new LinkedHashSet<>();
        for (String raw : names) {
            String name = StringUtils.trimToEmpty(raw);
            if (entries.containsKey(name)) {
                known.add(name);
            } else if (!name.isEmpty()) {
                log.warn("Ignore unknown agent tool name={}", name);
            }
        }
        return List.copyOf(known);
    }

    /**
     * 写入侧校验：未知名、半组、需要沙箱均拒绝，返回按目录顺序规范化的工具名。
     *
     * @param names 提交的工具名
     * @return 规范化后的工具名
     * @throws BusinessException 未知工具 / 组不完整 / 沙箱未开通
     */
    public List<String> validateSelection(Collection<String> names) {
        if (names == null || names.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<String> selected = new LinkedHashSet<>();
        for (String raw : names) {
            String name = StringUtils.trimToEmpty(raw);
            if (!entries.containsKey(name)) {
                throw new BusinessException(ErrorCode.AGENT_TOOL_UNKNOWN, name);
            }
            selected.add(name);
        }
        for (Map.Entry<String, List<String>> group : groupTools.entrySet()) {
            long count = group.getValue().stream().filter(selected::contains).count();
            if (count > 0 && count < group.getValue().size()) {
                throw new BusinessException(ErrorCode.AGENT_TOOL_GROUP_INCOMPLETE, group.getKey());
            }
        }
        for (String name : selected) {
            if (entries.get(name).requiresSandbox()) {
                throw new BusinessException(ErrorCode.AGENT_TOOL_SANDBOX_UNAVAILABLE, name);
            }
        }
        List<String> ordered = new ArrayList<>(selected.size());
        for (ToolGroupInfo group : groups) {
            for (ToolInfo tool : group.tools()) {
                if (selected.contains(tool.name())) {
                    ordered.add(tool.name());
                }
            }
        }
        return List.copyOf(ordered);
    }

    /**
     * 运行期取 Bean：未知名、半组、需要沙箱的工具都丢弃并记 WARN，绝不半装配。
     *
     * @param names 挂载工具名
     * @return 去重后的工具 Bean，按挂载顺序
     */
    public List<Object> toolsOf(Collection<String> names) {
        if (names == null || names.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<String> requested = new LinkedHashSet<>();
        for (String raw : names) {
            String name = StringUtils.trimToEmpty(raw);
            if (name.isEmpty()) {
                continue;
            }
            if (!entries.containsKey(name)) {
                log.warn("Drop unknown agent tool name={}", name);
                continue;
            }
            requested.add(name);
        }
        Set<String> accepted = new HashSet<>();
        for (Map.Entry<String, List<String>> group : groupTools.entrySet()) {
            long count = group.getValue().stream().filter(requested::contains).count();
            if (count == 0) {
                continue;
            }
            if (count < group.getValue().size()) {
                log.warn("Drop incomplete agent tool group={}", group.getKey());
                continue;
            }
            accepted.addAll(group.getValue());
        }
        List<Object> beans = new ArrayList<>();
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (String name : requested) {
            ToolEntry entry = entries.get(name);
            if (!accepted.contains(name)) {
                continue;
            }
            if (entry.requiresSandbox()) {
                log.warn("Drop sandbox-only agent tool name={}", name);
                continue;
            }
            if (seen.add(entry.bean())) {
                beans.add(entry.bean());
            }
        }
        return List.copyOf(beans);
    }

    /**
     * 运行期按挂载工具键解析可执行工具回调；遵循与 {@link #toolsOf(Collection)} 相同的过滤规则，
     * 未知名、半组与需要沙箱的工具均丢弃并记 WARN。
     *
     * @param names 挂载工具名
     * @return 工具名到 Spring AI 工具回调的映射
     */
    public Map<String, ToolCallback> toolCallbacks(Collection<String> names) {
        List<Object> beans = toolsOf(names);
        if (beans.isEmpty()) {
            return Map.of();
        }
        Set<String> requested = new HashSet<>();
        for (String raw : names) {
            String name = StringUtils.trimToEmpty(raw);
            if (!name.isEmpty()) {
                requested.add(name);
            }
        }
        Map<String, ToolCallback> callbacks = new LinkedHashMap<>();
        ToolCallback[] resolved = MethodToolCallbackProvider.builder().toolObjects(beans.toArray()).build()
                .getToolCallbacks();
        for (ToolCallback callback : resolved) {
            String name = callback.getToolDefinition().name();
            if (!requested.contains(name)) {
                continue;
            }
            ToolEntry entry = entries.get(name);
            if (entry == null) {
                continue;
            }
            // 工具方法均返回纯文本，运行时按原文回填模型而非默认的 JSON 字符串包装
            ToolCallback raw = org.springframework.ai.tool.method.MethodToolCallback.builder()
                    .toolDefinition(callback.getToolDefinition())
                    .toolMetadata(callback.getToolMetadata())
                    .toolMethod(entry.method())
                    .toolObject(entry.bean())
                    .toolCallResultConverter((result, returnType) -> result == null ? ""
                            : result instanceof String text ? text : String.valueOf(result))
                    .build();
            ToolTimeout timeout = toolProperties.timeoutFor(name);
            callbacks.put(name, ToolRunner.wrap(name, raw, timeout, chatProperties.toolResultMaxBytes()));
        }
        return Map.copyOf(callbacks);
    }

    private BuiltRegistry build(ApplicationContext applicationContext, String basePackage) {
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(acceptAll());
        Map<String, ToolEntry> entries = new LinkedHashMap<>();
        Map<String, String> groupOwner = new LinkedHashMap<>();
        Map<String, List<String>> groupTools = new LinkedHashMap<>();
        for (BeanDefinition definition : scanner.findCandidateComponents(basePackage)) {
            String className = definition.getBeanClassName();
            Class<?> type = resolveClass(className);
            List<Method> toolMethods = toolMethods(type);
            if (toolMethods.isEmpty()) {
                continue;
            }
            Object bean = resolveBean(applicationContext, type);
            boolean requiresSandbox = type.isAnnotationPresent(SandboxTool.class);
            String group = resolveGroup(type, toolMethods);
            if (groupOwner.putIfAbsent(group, className) != null) {
                throw new IllegalStateException("Duplicate tool group declaration: " + group);
            }
            List<String> names = new ArrayList<>(toolMethods.size());
            for (Method method : toolMethods) {
                Tool annotation = method.getAnnotation(Tool.class);
                String name = annotation.name().trim();
                if (name.isEmpty()) {
                    throw new IllegalStateException("Tool name must not be empty: " + className + "#" + method.getName());
                }
                if (entries.putIfAbsent(name, new ToolEntry(requiresSandbox, bean, method)) != null) {
                    throw new IllegalStateException("Duplicate tool name: " + name);
                }
                names.add(name);
            }
            names.sort(String::compareTo);
            groupTools.put(group, List.copyOf(names));
        }
        if (entries.isEmpty()) {
            throw new IllegalStateException("No @Tool method found in package " + basePackage);
        }
        List<ToolGroupInfo> groups = new ArrayList<>(groupTools.size());
        for (Map.Entry<String, List<String>> group : groupTools.entrySet()) {
            List<ToolInfo> tools = new ArrayList<>(group.getValue().size());
            boolean groupSandbox = false;
            for (String name : group.getValue()) {
                ToolEntry entry = entries.get(name);
                groupSandbox = groupSandbox || entry.requiresSandbox();
                String fallback = entry.method().getAnnotation(Tool.class).description();
                if (fallback.isBlank()) {
                    log.warn("Missing tool description annotation name={}", name);
                }
                tools.add(new ToolInfo(name, fallback, entry.requiresSandbox()));
            }
            String groupFallback = tools.getFirst().description();
            groups.add(new ToolGroupInfo(group.getKey(), groupFallback, groupSandbox, List.copyOf(tools)));
        }
        groups.sort(Comparator.comparing(ToolGroupInfo::group));
        return new BuiltRegistry(List.copyOf(groups), Map.copyOf(entries), Map.copyOf(groupTools));
    }

    private String resolveMessage(String key, String fallback) {
        return messageHelper.getWithFallback(key, fallback);
    }

    private record BuiltRegistry(List<ToolGroupInfo> groups, Map<String, ToolEntry> entries,
                                 Map<String, List<String>> groupTools) {
    }
}
