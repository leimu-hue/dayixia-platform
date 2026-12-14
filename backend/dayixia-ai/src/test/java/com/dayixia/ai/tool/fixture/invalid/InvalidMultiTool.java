package com.dayixia.ai.tool.fixture.invalid;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

/**
 * 注册表测试夹具：一个类声明多个工具却没有组声明，启动期应失败。
 */
public class InvalidMultiTool {

    @Tool(name = "bad_one", description = "First invalid tool.")
    public String one(@ToolParam(description = "Value") String value) {
        return value;
    }

    @Tool(name = "bad_two", description = "Second invalid tool.")
    public String two(@ToolParam(description = "Value") String value) {
        return value;
    }
}
