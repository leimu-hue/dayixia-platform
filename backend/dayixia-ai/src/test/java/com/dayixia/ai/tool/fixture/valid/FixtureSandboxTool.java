package com.dayixia.ai.tool.fixture.valid;

import com.dayixia.ai.tool.annotations.SandboxTool;
import com.dayixia.ai.tool.annotations.ToolGroup;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

/**
 * 注册表测试夹具：需要沙箱的工具，目录中可见但不可挂载。
 */
@SandboxTool
@ToolGroup("fixture_exec")
public class FixtureSandboxTool {

    @Tool(name = "fixture_exec", description = "Run a command in the sandbox.")
    public String exec(@ToolParam(description = "Command") String command) {
        return command;
    }
}
