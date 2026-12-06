package com.dayixia.ai.modelconfig.web;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.dayixia.ai.modelconfig.api.model.ChannelVO;
import com.dayixia.ai.modelconfig.impl.AiChannelService;
import com.dayixia.common.BusinessException;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.GlobalExceptionHandler;

/**
 * 通道管理接口层测试：参数绑定、Bean Validation 与错误码映射（对应测试计划 2.6）。
 */
@ExtendWith(MockitoExtension.class)
class AdminAiChannelControllerTest {

    @Mock
    private AiChannelService channelService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasename("messages");
        messageSource.setDefaultEncoding("UTF-8");
        Locale.setDefault(Locale.ENGLISH);
        mockMvc = MockMvcBuilders.standaloneSetup(new AdminAiChannelController(channelService))
                .setControllerAdvice(new GlobalExceptionHandler(messageSource))
                .build();
    }

    @Test
    void list_returnsUnifiedResponse() throws Exception {
        when(channelService.listChannels()).thenReturn(List.of(channelVO()));

        mockMvc.perform(get("/api/admin/ai/channels"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value(""))
                .andExpect(jsonPath("$.data[0].id").value(1))
                .andExpect(jsonPath("$.data[0].apiKeyMasked").value("****3f9a"))
                .andExpect(jsonPath("$.data[0].apiKeyConfigured").value(true))
                .andExpect(jsonPath("$.data[0].extParams.apiVersion").value("2024-06-01"))
                .andExpect(jsonPath("$.data[0].modelCount").value(3));
    }

    @Test
    void list_emptyReturnsEmptyArray() throws Exception {
        when(channelService.listChannels()).thenReturn(List.of());

        mockMvc.perform(get("/api/admin/ai/channels"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    void create_bindsRequestBodyAndReturnsChannel() throws Exception {
        when(channelService.createChannel(any())).thenReturn(channelVO());

        mockMvc.perform(post("/api/admin/ai/channels")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "brand": "小米",
                                  "name": "小米 MiMo 主通道",
                                  "protocol": "OPENAI_COMPATIBLE",
                                  "baseUrl": "https://api.xiaomimimo.com/v1",
                                  "apiKey": "sk-xxxxxxxxxxxxxxxx",
                                  "extParams": {"apiVersion": "2024-06-01"},
                                  "sort": 0
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value(1))
                .andExpect(jsonPath("$.data.protocol").value("OPENAI_COMPATIBLE"));
    }

    @Test
    void create_missingName_returns400ParamInvalid() throws Exception {
        mockMvc.perform(post("/api/admin/ai/channels")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "brand": "小米",
                                  "protocol": "OPENAI_COMPATIBLE",
                                  "baseUrl": "https://api.example.com/v1",
                                  "apiKey": "sk-xxxxxxxx"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001))
                .andExpect(jsonPath("$.msg").value(containsString("name")));
        verifyNoInteractions(channelService);
    }

    @Test
    void create_invalidBaseUrl_returns400ParamInvalid() throws Exception {
        mockMvc.perform(post("/api/admin/ai/channels")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "brand": "小米",
                                  "name": "通道",
                                  "protocol": "OPENAI_COMPATIBLE",
                                  "baseUrl": "ftp://api.example.com",
                                  "apiKey": "sk-xxxxxxxx"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));
        verifyNoInteractions(channelService);
    }

    @Test
    void create_blankApiKey_returns400ParamInvalid() throws Exception {
        mockMvc.perform(post("/api/admin/ai/channels")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "brand": "小米",
                                  "name": "通道",
                                  "protocol": "OPENAI_COMPATIBLE",
                                  "baseUrl": "https://api.example.com/v1",
                                  "apiKey": ""
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));
        verifyNoInteractions(channelService);
    }

    @Test
    void update_channelMissing_returns404() throws Exception {
        when(channelService.updateChannel(eq(99L), any()))
                .thenThrow(new BusinessException(ErrorCode.AI_CHANNEL_NOT_FOUND));

        mockMvc.perform(put("/api/admin/ai/channels/99")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "brand": "小米",
                                  "name": "通道",
                                  "protocol": "OPENAI_COMPATIBLE",
                                  "baseUrl": "https://api.example.com/v1",
                                  "apiKey": ""
                                }
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(40403));
    }

    @Test
    void changeStatus_illegalStatus_returns400ParamInvalid() throws Exception {
        mockMvc.perform(put("/api/admin/ai/channels/1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":2}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));
        verifyNoInteractions(channelService);
    }

    @Test
    void delete_channelNotEmpty_returns409() throws Exception {
        doThrow(new BusinessException(ErrorCode.AI_CHANNEL_NOT_EMPTY))
                .when(channelService).deleteChannel(1L);

        mockMvc.perform(delete("/api/admin/ai/channels/1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(40905));
    }

    @Test
    void delete_pathIdNotNumeric_returns400ParamInvalid() throws Exception {
        mockMvc.perform(delete("/api/admin/ai/channels/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));
        verifyNoInteractions(channelService);
    }

    private ChannelVO channelVO() {
        return new ChannelVO(1L, "小米", "小米 MiMo 主通道", "OPENAI_COMPATIBLE",
                "https://api.xiaomimimo.com/v1", "****3f9a", true,
                Map.of("apiVersion", "2024-06-01"), 1, 0, 3,
                "2026-12-06 10:00:00", "2026-12-06 10:00:00");
    }
}
