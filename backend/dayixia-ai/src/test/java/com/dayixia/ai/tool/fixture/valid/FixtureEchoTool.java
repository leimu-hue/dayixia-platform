package com.dayixia.ai.tool.fixture.valid;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

/**
 * 注册表测试夹具：单工具类，默认自成一组。
 */
public class FixtureEchoTool {

    @Tool(name = "fixture_echo", description = "Echo the given text.")
    public String echo(@ToolParam(description = "Text to echo") String text) {
        return text;
    }
}
