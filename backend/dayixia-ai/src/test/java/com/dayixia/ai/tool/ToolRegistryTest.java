package com.dayixia.ai.tool;

import com.dayixia.ai.tool.fixture.invalid.InvalidMultiTool;
import com.dayixia.ai.tool.fixture.valid.FixtureEchoTool;
import com.dayixia.ai.tool.fixture.valid.FixturePairTool;
import com.dayixia.ai.tool.fixture.valid.FixtureSandboxTool;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.common.i18n.MessageHelper;
import com.dayixia.common.i18n.MessageKeys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.context.support.StaticMessageSource;

import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 工具注册表测试（对应测试计划 2.10）：目录、整组校验与沙箱标记。
 */
class ToolRegistryTest {

    private GenericApplicationContext context;
    private ToolRegistry registry;

    @BeforeEach
    void setUp() {
        context = new GenericApplicationContext();
        context.registerBean(FixtureEchoTool.class);
        context.registerBean(FixturePairTool.class);
        context.registerBean(FixtureSandboxTool.class);
        context.refresh();
        registry = new ToolRegistry(context, new MessageHelper(new StaticMessageSource()),
                "com.dayixia.ai.tool.fixture.valid");
    }

    @AfterEach
    void tearDown() {
        context.close();
    }

    @Test
    void listGroups_sortsGroupsAndTools() {
        assertThat(registry.listGroups()).extracting(ToolGroupInfo::group)
                .containsExactly("fixture_echo", "fixture_exec", "fixture_group");
        ToolGroupInfo pair = registry.listGroups().get(2);
        assertThat(pair.tools()).extracting(ToolInfo::name)
                .containsExactly("fixture_first", "fixture_second");
    }

    @Test
    void listGroups_marksSandboxGroup() {
        ToolGroupInfo sandbox = registry.listGroups().get(1);
        assertThat(sandbox.requiresSandbox()).isTrue();
        assertThat(sandbox.tools().get(0).requiresSandbox()).isTrue();
    }

    @Test
    void listGroups_resolvesDescriptionsByRequestLocale() {
        StaticMessageSource source = new StaticMessageSource();
        source.addMessage(MessageKeys.toolDescription("fixture_echo"), Locale.ENGLISH, "Echo English");
        source.addMessage(MessageKeys.toolDescription("fixture_echo"), Locale.SIMPLIFIED_CHINESE, "回显");
        ToolRegistry localized = new ToolRegistry(context, new MessageHelper(source),
                "com.dayixia.ai.tool.fixture.valid");

        LocaleContextHolder.setLocale(Locale.ENGLISH);
        try {
            assertThat(localized.listGroups().get(0).tools().get(0).description()).isEqualTo("Echo English");
            LocaleContextHolder.setLocale(Locale.SIMPLIFIED_CHINESE);
            assertThat(localized.listGroups().get(0).tools().get(0).description()).isEqualTo("回显");
        } finally {
            LocaleContextHolder.resetLocaleContext();
        }
    }

    @Test
    void validateSelection_rejectsUnknownTool() {
        assertThatThrownBy(() -> registry.validateSelection(List.of("unknown_tool")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_TOOL_UNKNOWN));
    }

    @Test
    void validateSelection_rejectsPartialGroup() {
        assertThatThrownBy(() -> registry.validateSelection(List.of("fixture_first")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_TOOL_GROUP_INCOMPLETE));
    }

    @Test
    void validateSelection_rejectsSandboxTool() {
        assertThatThrownBy(() -> registry.validateSelection(List.of("fixture_exec")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_TOOL_SANDBOX_UNAVAILABLE));
    }

    @Test
    void validateSelection_returnsCatalogOrderAndDeduplicates() {
        assertThat(registry.validateSelection(List.of("fixture_second", "fixture_first",
                "fixture_first", "fixture_echo")))
                .containsExactly("fixture_echo", "fixture_first", "fixture_second");
    }

    @Test
    void toolsOf_dropsIncompleteGroupsAndKeepsDistinctBeans() {
        var tools = registry.toolsOf(List.of("fixture_first", "fixture_echo"));

        assertThat(tools).hasSize(1);
        assertThat(tools.get(0)).isInstanceOf(FixtureEchoTool.class);
    }

    @Test
    void toolsOf_fullGroupReturnsSingleBean() {
        var tools = registry.toolsOf(List.of("fixture_first", "fixture_second"));

        assertThat(tools).hasSize(1);
        assertThat(tools.get(0)).isInstanceOf(FixturePairTool.class);
    }

    @Test
    void toolsOf_dropsUnknownAndSandboxTools() {
        assertThat(registry.toolsOf(List.of("fixture_exec", "nope"))).isEmpty();
    }

    @Test
    void buildFailsWhenMultiToolClassHasNoGroup() {
        GenericApplicationContext invalid = new GenericApplicationContext();
        invalid.registerBean(InvalidMultiTool.class);
        invalid.refresh();
        try {
            assertThatThrownBy(() -> new ToolRegistry(invalid, new MessageHelper(new StaticMessageSource()),
                    "com.dayixia.ai.tool.fixture.invalid"))
                    .isInstanceOf(IllegalStateException.class);
        } finally {
            invalid.close();
        }
    }
}
