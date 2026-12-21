package com.dayixia.ai.agent.web;

import com.dayixia.ai.agent.api.model.AgentPageQuery;
import com.dayixia.ai.agent.service.AgentService;
import com.dayixia.ai.tool.ToolGroupInfo;
import com.dayixia.ai.tool.ToolInfo;
import com.dayixia.ai.tool.ToolRegistry;
import com.dayixia.common.GlobalExceptionHandler;
import com.dayixia.common.PageResult;
import com.dayixia.common.i18n.MessageHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Locale;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 智能体接口层测试（对应测试计划 2.19）：参数绑定、Bean Validation、统一响应与工具目录。
 */
@ExtendWith(MockitoExtension.class)
class AdminAgentControllerTest {

    private Locale originalLocale;

    @Mock
    private AgentService agentService;
    @Mock
    private ToolRegistry toolRegistry;

    private MockMvc mockMvc;
    private MockMvc toolsMockMvc;

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasename("messages");
        messageSource.setDefaultEncoding("UTF-8");
        originalLocale = Locale.getDefault();
        Locale.setDefault(Locale.ENGLISH);
        GlobalExceptionHandler handler = new GlobalExceptionHandler(new MessageHelper(messageSource));
        mockMvc = MockMvcBuilders.standaloneSetup(new AdminAgentController(agentService))
                .setControllerAdvice(handler)
                .build();
        toolsMockMvc = MockMvcBuilders.standaloneSetup(new AdminAgentToolController(toolRegistry))
                .setControllerAdvice(handler)
                .build();
    }

    @Test
    void pageBindsQueryAndWrapsResult() throws Exception {
        when(agentService.page(any())).thenReturn(new PageResult<>(0, 1, 10, List.of()));

        mockMvc.perform(get("/api/admin/ai/agents")
                        .param("page", "1")
                        .param("size", "10")
                        .param("keyword", "代码")
                        .param("status", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(0));

        verify(agentService).page(new AgentPageQuery(1, 10, "代码", 1));
    }

    @Test
    void createRejectsMissingRequiredFields() throws Exception {
        mockMvc.perform(post("/api/admin/ai/agents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"systemPrompt\":\"p\",\"modelIds\":[1],\"defaultModelId\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));

        verify(agentService, never()).create(any());
    }

    @Test
    void statusRejectsOutOfRangeValue() throws Exception {
        mockMvc.perform(put("/api/admin/ai/agents/7/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":2}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));

        verify(agentService, never()).changeStatus(anyLong(), any());
    }

    @Test
    void statusAndDeleteDelegateToService() throws Exception {
        mockMvc.perform(put("/api/admin/ai/agents/7/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(delete("/api/admin/ai/agents/7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        verify(agentService).changeStatus(7L, 0);
        verify(agentService).delete(7L);
    }

    @Test
    void toolCatalogMapsGroupsInOrder() throws Exception {
        when(toolRegistry.listGroups()).thenReturn(List.of(
                new ToolGroupInfo("read_file", "读取文件", false,
                        List.of(new ToolInfo("read_file", "读取文件", false))),
                new ToolGroupInfo("skill", "技能", false,
                        List.of(new ToolInfo("skill", "加载技能", false),
                                new ToolInfo("skill_resource", "读取资源", false)))));

        toolsMockMvc.perform(get("/api/admin/ai/tools"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].group").value("read_file"))
                .andExpect(jsonPath("$.data[0].tools[0].requiresSandbox").value(false))
                .andExpect(jsonPath("$.data[1].group").value("skill"))
                .andExpect(jsonPath("$.data[1].tools.length()").value(2));
    }

    @AfterEach
    void restoreLocale() {
        Locale.setDefault(originalLocale);
    }
}
