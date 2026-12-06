package com.dayixia.ai.modelconfig.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.dayixia.ai.modelconfig.api.enums.ConnectivityCategory;
import com.dayixia.ai.modelconfig.api.enums.Modality;
import com.dayixia.ai.modelconfig.api.model.ModelPageQuery;
import com.dayixia.ai.modelconfig.api.model.ModelTestResultVO;
import com.dayixia.ai.modelconfig.api.model.ModelVO;
import com.dayixia.ai.modelconfig.impl.AiModelService;
import com.dayixia.common.BusinessException;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.GlobalExceptionHandler;
import com.dayixia.common.PageResult;

/**
 * 妯″瀷绠＄悊鎺ュ彛灞傛祴璇曪細鍙傛暟缁戝畾銆佹ā鎬佹牎楠屻€侀粯璁ゆā鍨嬩繚鎶や笌娴嬭瘯缁撴灉缁撴瀯锛堝搴旀祴璇曡鍒?2.6锛夈€? */
@ExtendWith(MockitoExtension.class)
class AdminAiModelControllerTest {

    @Mock
    private AiModelService modelService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasename("messages");
        messageSource.setDefaultEncoding("UTF-8");
        Locale.setDefault(Locale.ENGLISH);
        mockMvc = MockMvcBuilders.standaloneSetup(new AdminAiModelController(modelService))
                .setControllerAdvice(new GlobalExceptionHandler(messageSource))
                .build();
    }

    @Test
    void page_bindsQueryAndReturnsPageStructure() throws Exception {
        when(modelService.pageModels(any())).thenReturn(new PageResult<>(1, 1, 10, List.of(modelVO(true))));

        mockMvc.perform(get("/api/admin/ai/models")
                        .param("channelId", "1")
                        .param("page", "1")
                        .param("size", "10")
                        .param("keyword", "MiMo")
                        .param("status", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(10))
                .andExpect(jsonPath("$.data.list[0].id").value(10))
                .andExpect(jsonPath("$.data.list[0].channelName").value("灏忕背 MiMo 涓婚€氶亾"))
                .andExpect(jsonPath("$.data.list[0].inputModalities[0]").value("TEXT"))
                .andExpect(jsonPath("$.data.list[0].isDefault").value(true))
                .andExpect(jsonPath("$.data.list[0].extParams.top_p").value(0.9));

        ArgumentCaptor<ModelPageQuery> captor = ArgumentCaptor.forClass(ModelPageQuery.class);
        verify(modelService).pageModels(captor.capture());
        assertThat(captor.getValue()).isEqualTo(new ModelPageQuery(1L, 1, 10, "MiMo", 1));
    }

    @Test
    void page_defaultPagingUsesFirstPageAndSize10() throws Exception {
        when(modelService.pageModels(any())).thenReturn(new PageResult<>(0, 1, 10, List.of()));

        mockMvc.perform(get("/api/admin/ai/models"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list").isEmpty());

        ArgumentCaptor<ModelPageQuery> captor = ArgumentCaptor.forClass(ModelPageQuery.class);
        verify(modelService).pageModels(captor.capture());
        assertThat(captor.getValue()).isEqualTo(new ModelPageQuery(null, 1, 10, null, null));
    }

    @Test
    void create_bindsRequestBodyAndReturnsModel() throws Exception {
        when(modelService.createModel(any())).thenReturn(modelVO(false));

        mockMvc.perform(post("/api/admin/ai/models")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "channelId": 1,
                                  "modelKey": "MiMo-V2.5-Pro",
                                  "displayName": "MiMo V2.5 Pro",
                                  "inputModalities": ["TEXT", "IMAGE"],
                                  "outputModalities": ["TEXT"],
                                  "temperature": 1.00,
                                  "maxTokens": 4096,
                                  "extParams": {"top_p": 0.9},
                                  "sort": 0
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value(10))
                .andExpect(jsonPath("$.data.inputModalities").isArray())
                .andExpect(jsonPath("$.data.isDefault").value(false));
    }

    @Test
    void create_unknownModality_returns400ParamInvalid() throws Exception {
        mockMvc.perform(post("/api/admin/ai/models")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "channelId": 1,
                                  "modelKey": "model-x",
                                  "displayName": "妯″瀷X",
                                  "inputModalities": ["TEXT"],
                                  "outputModalities": ["TEXT2"]
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));
        verifyNoInteractions(modelService);
    }

    @Test
    void create_missingChannelId_returns400ParamInvalid() throws Exception {
        mockMvc.perform(post("/api/admin/ai/models")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "modelKey": "model-x",
                                  "displayName": "妯″瀷X",
                                  "inputModalities": ["TEXT"],
                                  "outputModalities": ["TEXT"]
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001))
                .andExpect(jsonPath("$.msg").value(containsString("channelId")));
        verifyNoInteractions(modelService);
    }

    @Test
    void update_defaultModelToNonText_returns422() throws Exception {
        when(modelService.updateModel(eq(10L), any()))
                .thenThrow(new BusinessException(ErrorCode.AI_MODEL_OUTPUT_TEXT_REQUIRED));

        mockMvc.perform(put("/api/admin/ai/models/10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "modelKey": "MiMo-V2.5-Pro",
                                  "displayName": "MiMo V2.5 Pro",
                                  "inputModalities": ["TEXT"],
                                  "outputModalities": ["IMAGE"]
                                }
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value(42204));
    }

    @Test
    void changeStatus_defaultModel_returns422() throws Exception {
        doThrow(new BusinessException(ErrorCode.AI_DEFAULT_MODEL_PROTECTED))
                .when(modelService).changeStatus(10L, 0);

        mockMvc.perform(put("/api/admin/ai/models/10/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":0}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value(42202));
    }

    @Test
    void setDefault_modelNotAvailable_returns422() throws Exception {
        doThrow(new BusinessException(ErrorCode.AI_MODEL_NOT_AVAILABLE))
                .when(modelService).setDefault(10L);

        mockMvc.perform(put("/api/admin/ai/models/10/default"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value(42206));
    }

    @Test
    void delete_defaultModel_returns422() throws Exception {
        doThrow(new BusinessException(ErrorCode.AI_DEFAULT_MODEL_PROTECTED))
                .when(modelService).deleteModel(10L);

        mockMvc.perform(delete("/api/admin/ai/models/10"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value(42202));
    }

    @Test
    void test_returnsFailureResultWithCategory() throws Exception {
        when(modelService.testModel(10L))
                .thenReturn(new ModelTestResultVO(false, ConnectivityCategory.AUTH_FAILED, 133L, "HTTP 401"));

        mockMvc.perform(post("/api/admin/ai/models/10/test"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.success").value(false))
                .andExpect(jsonPath("$.data.category").value("AUTH_FAILED"))
                .andExpect(jsonPath("$.data.latencyMs").value(133));
    }

    @Test
    void test_nonTextModel_returns422() throws Exception {
        when(modelService.testModel(10L))
                .thenThrow(new BusinessException(ErrorCode.AI_MODEL_NOT_TESTABLE));

        mockMvc.perform(post("/api/admin/ai/models/10/test"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value(42205));
    }

    @Test
    void pathIdNotNumeric_returns400ParamInvalid() throws Exception {
        mockMvc.perform(put("/api/admin/ai/models/abc/default"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));
        verifyNoInteractions(modelService);
    }

    private ModelVO modelVO(boolean isDefault) {
        return new ModelVO(10L, 1L, "灏忕背 MiMo 涓婚€氶亾", "MiMo-V2.5-Pro", "MiMo V2.5 Pro",
                List.of(Modality.TEXT, Modality.IMAGE), List.of(Modality.TEXT),
                new BigDecimal("1.00"), 0, Map.of("top_p", 0.9), isDefault, 1, 0,
                "2026-12-06 11:00:00", "2026-12-06 11:00:00");
    }
}
