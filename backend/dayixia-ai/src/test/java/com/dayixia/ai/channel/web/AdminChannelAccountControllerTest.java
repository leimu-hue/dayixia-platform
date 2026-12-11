package com.dayixia.ai.channel.web;

import com.dayixia.ai.channel.api.model.ChannelAccountBindingRequest;
import com.dayixia.ai.channel.api.model.ChannelAccountVO;
import com.dayixia.ai.channel.service.ChannelAccountService;
import com.dayixia.ai.channel.support.ChannelTypeCatalog;
import com.dayixia.common.GlobalExceptionHandler;
import com.dayixia.common.PageResult;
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
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 渠道账号接口层测试（对应测试计划 2.10）。
 */
@ExtendWith(MockitoExtension.class)
class AdminChannelAccountControllerTest {

    @Mock
    private ChannelAccountService accountService;

    private MockMvc mockMvc;
    private MockMvc typeMockMvc;

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasename("messages");
        messageSource.setDefaultEncoding("UTF-8");
        Locale.setDefault(Locale.ENGLISH);
        GlobalExceptionHandler handler = new GlobalExceptionHandler(messageSource);
        mockMvc = MockMvcBuilders.standaloneSetup(new AdminChannelAccountController(accountService))
                .setControllerAdvice(handler)
                .build();
        typeMockMvc = MockMvcBuilders.standaloneSetup(
                        new AdminChannelTypeController(new ChannelTypeCatalog()))
                .setControllerAdvice(handler)
                .build();
    }

    @Test
    void typeCatalogReturnsPlatformAndQq() throws Exception {
        typeMockMvc.perform(get("/api/admin/ai/channel-types"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].type").value("PLATFORM"))
                .andExpect(jsonPath("$.data[0].builtIn").value(true))
                .andExpect(jsonPath("$.data[1].type").value("QQ"))
                .andExpect(jsonPath("$.data[1].credentialFields[0].key").value("appId"));
    }

    @Test
    void pageBindsQueryAndWrapsResult() throws Exception {
        when(accountService.page(any())).thenReturn(new PageResult<>(1, 1, 10, List.of(vo())));

        mockMvc.perform(get("/api/admin/ai/channel-accounts")
                        .param("page", "1")
                        .param("size", "10")
                        .param("channelType", "QQ")
                        .param("status", "1")
                        .param("keyword", "bot"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list[0].accountKey").value("bot-1"))
                .andExpect(jsonPath("$.data.list[0].boundAgentName").value("代码助手"));
    }

    @Test
    void createRejectsMissingRequiredFields() throws Exception {
        mockMvc.perform(post("/api/admin/ai/channel-accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));
    }

    @Test
    void createDelegatesAndReturnsDetail() throws Exception {
        when(accountService.create(any())).thenReturn(vo());

        mockMvc.perform(post("/api/admin/ai/channel-accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channelType\":\"QQ\",\"accountKey\":\"bot-1\","
                                + "\"credential\":{\"appId\":\"a\",\"appSecret\":\"s\"},\"sort\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accountKey").value("bot-1"));
    }

    @Test
    void statusRejectsMissingValue() throws Exception {
        mockMvc.perform(put("/api/admin/ai/channel-accounts/2/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));
    }

    @Test
    void bindingRejectsMissingBound() throws Exception {
        mockMvc.perform(put("/api/admin/ai/channel-accounts/1/agent-binding")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"agentId\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));
    }

    @Test
    void bindingDelegatesRequest() throws Exception {
        mockMvc.perform(put("/api/admin/ai/channel-accounts/1/agent-binding")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"agentId\":1,\"bound\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        verify(accountService).setAgentBinding(eq(1L), eq(new ChannelAccountBindingRequest(1L, true)));
    }

    @Test
    void deleteDelegatesToService() throws Exception {
        mockMvc.perform(delete("/api/admin/ai/channel-accounts/2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        verify(accountService).delete(2L);
    }

    @Test
    void nonNumericPathVariableIsParamInvalid() throws Exception {
        mockMvc.perform(get("/api/admin/ai/channel-accounts/not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));
    }

    private ChannelAccountVO vo() {
        return new ChannelAccountVO(2L, "QQ", "bot-1", "QQ 机器人", 1, 0, false, true, true,
                Map.of(), true, 7L, "代码助手", "2026-12-10 09:30:00", "2026-12-10 10:20:00");
    }
}
