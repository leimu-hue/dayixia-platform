package com.dayixia.ai.tool.fixture.valid;

import com.dayixia.ai.tool.annotations.ToolGroup;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

/**
 * 注册表测试夹具：显式声明工具组，两个工具必须整组挂载。
 */
@ToolGroup("fixture_group")
public class FixturePairTool {

    @Tool(name = "fixture_first", description = "First half of the fixture group.")
    public String first(@ToolParam(description = "Value") String value) {
        return value;
    }

    @Tool(name = "fixture_second", description = "Second half of the fixture group.")
    public String second(@ToolParam(description = "Value") String value) {
        return value;
    }
}
