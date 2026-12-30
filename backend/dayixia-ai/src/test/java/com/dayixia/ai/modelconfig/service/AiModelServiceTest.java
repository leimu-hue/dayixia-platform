package com.dayixia.ai.modelconfig.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.dayixia.ai.modelconfig.api.ModelReferenceChecker;
import com.dayixia.ai.modelconfig.api.enums.ConnectivityCategory;
import com.dayixia.ai.modelconfig.api.enums.Modality;
import com.dayixia.ai.modelconfig.api.enums.ModelProtocol;
import com.dayixia.ai.modelconfig.api.model.*;
import com.dayixia.ai.modelconfig.converter.AiModelConverter;
import com.dayixia.ai.modelconfig.entity.AiChannel;
import com.dayixia.ai.modelconfig.entity.AiModel;
import com.dayixia.ai.modelconfig.mapper.AiChannelMapper;
import com.dayixia.ai.modelconfig.mapper.AiModelMapper;
import com.dayixia.ai.support.ExtParamsCodec;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.PageResult;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.common.enums.YesNo;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 模型管理、默认模型保护与连通性测试编排行为测试（对应测试计划 2.2、2.3）。
 */
@ExtendWith(MockitoExtension.class)
class AiModelServiceTest {

    @Mock
    private AiModelMapper modelMapper;
    @Mock
    private AiChannelMapper channelMapper;
    @Mock
    private AiModelConverter modelConverter;
    @Mock
    private ExtParamsCodec extParamsCodec;
    @Mock
    private ModelConnectivityTester connectivityTester;
    @Mock
    private ModelReferenceChecker modelReferenceChecker;

    private AiModelService modelService;

    @BeforeEach
    void setUp() {
        modelService = new AiModelService(modelMapper, channelMapper, modelConverter, extParamsCodec,
                connectivityTester, modelReferenceChecker);
    }

    @Test
    @SuppressWarnings("unchecked")
    void pageModels_normalizesPagingAndFillsChannelName() {
        Page<AiModel> page = new Page<>(1, 100);
        page.setRecords(List.of(model(10L, 1L, "MiMo-V2.5-Pro", "TEXT")));
        page.setTotal(1);
        when(modelMapper.selectPageByCondition(any(), eq(1L), eq("Mi"), eq(EnabledStatus.ENABLED), eq(Modality.TEXT)))
                .thenReturn(page);
        when(channelMapper.selectNamesByIds(Set.of(1L))).thenReturn(List.of(channel(1L, "MiMo主通道")));
        ModelVO vo = vo(10L, true);
        when(modelConverter.toVO(any(AiModel.class), eq("MiMo主通道"))).thenReturn(vo);

        PageResult<ModelVO> result = modelService.pageModels(new ModelPageQuery(1L, 0, 101, "Mi", 1, Modality.TEXT));

        assertThat(result.total()).isEqualTo(1);
        assertThat(result.page()).isEqualTo(1);
        assertThat(result.size()).isEqualTo(100);
        assertThat(result.list()).containsExactly(vo);
        ArgumentCaptor<IPage<AiModel>> pageCaptor = ArgumentCaptor.forClass(IPage.class);
        verify(modelMapper).selectPageByCondition(pageCaptor.capture(), eq(1L), eq("Mi"), eq(EnabledStatus.ENABLED),
                eq(Modality.TEXT));
        assertThat(pageCaptor.getValue().getCurrent()).isEqualTo(1);
        assertThat(pageCaptor.getValue().getSize()).isEqualTo(100);
    }

    @Test
    void pageModels_emptyPageDoesNotQueryChannels() {
        when(modelMapper.selectPageByCondition(any(), isNull(), isNull(), isNull(), isNull()))
                .thenReturn(new Page<>(1, 10));

        PageResult<ModelVO> result = modelService.pageModels(new ModelPageQuery(null, null, null, null, null));

        assertThat(result.total()).isZero();
        assertThat(result.list()).isEmpty();
        verify(channelMapper, never()).selectNamesByIds(any());
    }

    @Test
    void createModel_nonTextOutputForcesDefaultParameters() {
        when(channelMapper.selectById(1L)).thenReturn(channel(1L, "MiMo主通道"));
        when(modelMapper.existsByChannelIdAndModelKey(1L, "img-model", null)).thenReturn(false);
        when(extParamsCodec.normalizeForModel(null)).thenReturn("{}");
        when(modelMapper.insert(any(AiModel.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, AiModel.class).setId(10L);
            return 1;
        });
        ModelVO created = vo(10L, false);
        when(modelConverter.toVO(any(AiModel.class), eq("MiMo主通道"))).thenReturn(created);
        ModelCreateRequest request = new ModelCreateRequest(1L, "img-model", "图片模型",
                List.of(Modality.TEXT), List.of(Modality.IMAGE), new BigDecimal("1.50"), 1024, null, null, null);

        assertThat(modelService.createModel(request)).isSameAs(created);

        ArgumentCaptor<AiModel> captor = ArgumentCaptor.forClass(AiModel.class);
        verify(modelMapper).insert(captor.capture());
        AiModel inserted = captor.getValue();
        assertThat(inserted.getInputModalities()).isEqualTo("TEXT");
        assertThat(inserted.getOutputModalities()).isEqualTo("IMAGE");
        assertThat(inserted.getTemperature()).isEqualByComparingTo("1.00");
        assertThat(inserted.getMaxTokens()).isZero();
        assertThat(inserted.getContextWindowTokens()).isEqualTo(262144);
        assertThat(inserted.getIsDefault()).isEqualTo(YesNo.NO);
        assertThat(inserted.getStatus()).isEqualTo(EnabledStatus.ENABLED);
        assertThat(inserted.getSort()).isZero();
    }

    @Test
    void createModel_textOutputNormalizesModalitiesAndKeepsParameters() {
        when(channelMapper.selectById(1L)).thenReturn(channel(1L, "MiMo主通道"));
        when(modelMapper.existsByChannelIdAndModelKey(1L, "MiMo-V2.5-Pro", null)).thenReturn(false);
        when(extParamsCodec.normalizeForModel(Map.of("top_p", 0.9))).thenReturn("{\"top_p\":0.9}");
        when(modelMapper.insert(any(AiModel.class))).thenReturn(1);
        when(modelConverter.toVO(any(AiModel.class), eq("MiMo主通道"))).thenReturn(vo(10L, false));
        ModelCreateRequest request = new ModelCreateRequest(1L, "MiMo-V2.5-Pro", "MiMo V2.5 Pro",
                List.of(Modality.IMAGE, Modality.TEXT, Modality.IMAGE), List.of(Modality.TEXT),
                new BigDecimal("0.70"), 4096, null, Map.of("top_p", 0.9), 5);

        modelService.createModel(request);

        ArgumentCaptor<AiModel> captor = ArgumentCaptor.forClass(AiModel.class);
        verify(modelMapper).insert(captor.capture());
        assertThat(captor.getValue().getInputModalities()).isEqualTo("TEXT,IMAGE");
        assertThat(captor.getValue().getTemperature()).isEqualByComparingTo("0.70");
        assertThat(captor.getValue().getMaxTokens()).isEqualTo(4096);
        assertThat(captor.getValue().getExtParams()).isEqualTo("{\"top_p\":0.9}");
        assertThat(captor.getValue().getSort()).isEqualTo(5);
    }

    @Test
    void createModel_duplicateKey_throws() {
        when(channelMapper.selectById(1L)).thenReturn(channel(1L, "MiMo主通道"));
        when(modelMapper.existsByChannelIdAndModelKey(1L, "dup-model", null)).thenReturn(true);

        assertThatThrownBy(() -> modelService.createModel(request(1L, "dup-model")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_MODEL_KEY_EXISTS));
        verify(modelMapper, never()).insert(any(AiModel.class));
    }

    @Test
    void createModel_duplicateKeyRace_throwsKeyExists() {
        when(channelMapper.selectById(1L)).thenReturn(channel(1L, "MiMo主通道"));
        when(modelMapper.existsByChannelIdAndModelKey(1L, "race-model", null)).thenReturn(false);
        when(extParamsCodec.normalizeForModel(null)).thenReturn("{}");
        when(modelMapper.insert(any(AiModel.class)))
                .thenThrow(new DuplicateKeyException("uk_ai_model_channel_model"));

        assertThatThrownBy(() -> modelService.createModel(request(1L, "race-model")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_MODEL_KEY_EXISTS));
    }

    @Test
    void createModel_channelMissing_throws() {
        when(channelMapper.selectById(99L)).thenReturn(null);

        assertThatThrownBy(() -> modelService.createModel(request(99L, "model")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_CHANNEL_NOT_FOUND));
    }

    @Test
    void createModel_validatesContextWindowTokens() {
        when(channelMapper.selectById(1L)).thenReturn(channel(1L, "MiMo主通道"));
        when(modelMapper.existsByChannelIdAndModelKey(1L, "ctx-model", null)).thenReturn(false);
        for (Integer invalid : new Integer[]{0, -1, 10000001}) {
            ModelCreateRequest request = new ModelCreateRequest(1L, "ctx-model", "展示名",
                    List.of(Modality.TEXT), List.of(Modality.TEXT), null, null, invalid, null, null);
            assertThatThrownBy(() -> modelService.createModel(request))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        }
        verify(modelMapper, never()).insert(any(AiModel.class));
    }

    @Test
    void updateModel_contextWindowTokensNullKeepsOriginalAndValueUpdates() {
        AiModel existing = model(10L, 1L, "MiMo-V2.5-Pro", "TEXT");
        existing.setContextWindowTokens(128000);
        when(modelMapper.selectById(10L)).thenReturn(existing);
        when(modelMapper.updateById(any(AiModel.class))).thenReturn(1);
        when(channelMapper.selectById(1L)).thenReturn(channel(1L, "MiMo主通道"));
        when(modelConverter.toVO(any(AiModel.class), eq("MiMo主通道"))).thenReturn(vo(10L, false));
        ModelUpdateRequest keep = new ModelUpdateRequest("MiMo-V2.5-Pro", "展示名",
                List.of(Modality.TEXT), List.of(Modality.TEXT), null, null, null, null, 0);

        modelService.updateModel(10L, keep);

        ArgumentCaptor<AiModel> captor = ArgumentCaptor.forClass(AiModel.class);
        verify(modelMapper).updateById(captor.capture());
        assertThat(captor.getValue().getContextWindowTokens()).isNull();

        ModelUpdateRequest change = new ModelUpdateRequest("MiMo-V2.5-Pro", "展示名",
                List.of(Modality.TEXT), List.of(Modality.TEXT), null, null, 128000, null, 0);
        modelService.updateModel(10L, change);
        verify(modelMapper, org.mockito.Mockito.times(2)).updateById(captor.capture());
        assertThat(captor.getValue().getContextWindowTokens()).isEqualTo(128000);
    }

    @Test
    void updateModel_turnsDefaultModelIntoNonText_throws() {
        AiModel existing = model(10L, 1L, "MiMo-V2.5-Pro", "TEXT");
        existing.setIsDefault(YesNo.YES);
        when(modelMapper.selectById(10L)).thenReturn(existing);
        ModelUpdateRequest request = new ModelUpdateRequest("MiMo-V2.5-Pro", "MiMo V2.5 Pro",
                List.of(Modality.TEXT), List.of(Modality.IMAGE), new BigDecimal("1.00"), 0, null, null, 0);

        assertThatThrownBy(() -> modelService.updateModel(10L, request))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_MODEL_OUTPUT_TEXT_REQUIRED));
        verify(modelMapper, never()).updateById(any(AiModel.class));
    }

    @Test
    void updateModel_nullExtParamsKeepsStoredValue() {
        AiModel existing = model(10L, 1L, "MiMo-V2.5-Pro", "TEXT");
        when(modelMapper.selectById(10L)).thenReturn(existing);
        when(modelMapper.updateById(any(AiModel.class))).thenReturn(1);
        when(channelMapper.selectById(1L)).thenReturn(channel(1L, "MiMo主通道"));
        when(modelConverter.toVO(any(AiModel.class), eq("MiMo主通道"))).thenReturn(vo(10L, false));
        ModelUpdateRequest request = new ModelUpdateRequest("MiMo-V2.5-Pro", "新展示名",
                List.of(Modality.TEXT), List.of(Modality.TEXT), new BigDecimal("0.50"), 100, null, null, 0);

        modelService.updateModel(10L, request);

        ArgumentCaptor<AiModel> captor = ArgumentCaptor.forClass(AiModel.class);
        verify(modelMapper).updateById(captor.capture());
        assertThat(captor.getValue().getExtParams()).isNull();
        assertThat(captor.getValue().getTemperature()).isEqualByComparingTo("0.50");
        assertThat(captor.getValue().getMaxTokens()).isEqualTo(100);
    }

    @Test
    void updateModel_emptyExtParamsClearsStoredValue() {
        AiModel existing = model(10L, 1L, "MiMo-V2.5-Pro", "TEXT");
        when(modelMapper.selectById(10L)).thenReturn(existing);
        when(extParamsCodec.normalizeForModel(Map.of())).thenReturn("{}");
        when(modelMapper.updateById(any(AiModel.class))).thenReturn(1);
        when(channelMapper.selectById(1L)).thenReturn(channel(1L, "MiMo主通道"));
        when(modelConverter.toVO(any(AiModel.class), eq("MiMo主通道"))).thenReturn(vo(10L, false));
        ModelUpdateRequest request = new ModelUpdateRequest("MiMo-V2.5-Pro", "MiMo V2.5 Pro",
                List.of(Modality.TEXT), List.of(Modality.TEXT), null, null, null, Map.of(), 0);

        modelService.updateModel(10L, request);

        ArgumentCaptor<AiModel> captor = ArgumentCaptor.forClass(AiModel.class);
        verify(modelMapper).updateById(captor.capture());
        assertThat(captor.getValue().getExtParams()).isEqualTo("{}");
    }

    @Test
    void updateModel_concurrentlyDeleted_throwsNotFound() {
        AiModel existing = model(10L, 1L, "MiMo-V2.5-Pro", "TEXT");
        when(modelMapper.selectById(10L)).thenReturn(existing, (AiModel) null);
        when(modelMapper.updateById(any(AiModel.class))).thenReturn(1);
        ModelUpdateRequest request = new ModelUpdateRequest("MiMo-V2.5-Pro", "MiMo V2.5 Pro",
                List.of(Modality.TEXT), List.of(Modality.TEXT), null, null, null, null, 0);

        assertThatThrownBy(() -> modelService.updateModel(10L, request))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_MODEL_NOT_FOUND));
    }

    @Test
    void updateModel_duplicateKey_throws() {
        AiModel existing = model(10L, 1L, "old-key", "TEXT");
        when(modelMapper.selectById(10L)).thenReturn(existing);
        when(modelMapper.existsByChannelIdAndModelKey(1L, "new-key", 10L)).thenReturn(true);

        assertThatThrownBy(() -> modelService.updateModel(10L,
                new ModelUpdateRequest("new-key", "展示名", List.of(Modality.TEXT), List.of(Modality.TEXT),
                        null, null, null, null, 0)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_MODEL_KEY_EXISTS));
    }

    @Test
    void updateModel_notFound_throws() {
        when(modelMapper.selectById(99L)).thenReturn(null);

        assertThatThrownBy(() -> modelService.updateModel(99L,
                new ModelUpdateRequest("key", "展示名", List.of(Modality.TEXT), List.of(Modality.TEXT),
                        null, null, null, null, 0)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_MODEL_NOT_FOUND));
    }

    @Test
    void changeStatus_disableDefaultModel_throws() {
        AiModel existing = model(10L, 1L, "MiMo-V2.5-Pro", "TEXT");
        existing.setIsDefault(YesNo.YES);
        when(modelMapper.selectById(10L)).thenReturn(existing);

        assertThatThrownBy(() -> modelService.changeStatus(10L, EnabledStatus.DISABLED.code()))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_DEFAULT_MODEL_PROTECTED));
    }

    @Test
    void changeStatus_invalidStatus_throws() {
        assertThatThrownBy(() -> modelService.changeStatus(10L, 2))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
    }

    @Test
    void setDefault_alreadyDefault_isIdempotent() {
        AiModel existing = model(10L, 1L, "MiMo-V2.5-Pro", "TEXT");
        existing.setIsDefault(YesNo.YES);
        when(modelMapper.selectById(10L)).thenReturn(existing);
        when(channelMapper.selectById(1L)).thenReturn(channel(1L, "MiMo主通道"));

        modelService.setDefault(10L);

        verify(modelMapper, never()).clearDefault(any());
        verify(modelMapper, never()).updateById(any(AiModel.class));
    }

    @Test
    void setDefault_switchesDefaultInOneFlow() {
        AiModel existing = model(10L, 1L, "MiMo-V2.5-Pro", "TEXT");
        when(modelMapper.selectById(10L)).thenReturn(existing);
        when(channelMapper.selectById(1L)).thenReturn(channel(1L, "MiMo主通道"));
        when(modelMapper.clearDefault(10L)).thenReturn(1);
        when(modelMapper.updateById(any(AiModel.class))).thenReturn(1);

        modelService.setDefault(10L);

        verify(modelMapper).clearDefault(10L);
        ArgumentCaptor<AiModel> captor = ArgumentCaptor.forClass(AiModel.class);
        verify(modelMapper).updateById(captor.capture());
        assertThat(captor.getValue().getIsDefault()).isEqualTo(YesNo.YES);
    }

    @Test
    void setDefault_disabledModel_throws() {
        AiModel existing = model(10L, 1L, "MiMo-V2.5-Pro", "TEXT");
        existing.setStatus(EnabledStatus.DISABLED);
        when(modelMapper.selectById(10L)).thenReturn(existing);
        when(channelMapper.selectById(1L)).thenReturn(channel(1L, "MiMo主通道"));

        assertThatThrownBy(() -> modelService.setDefault(10L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_MODEL_NOT_AVAILABLE));
    }

    @Test
    void setDefault_disabledChannel_throws() {
        AiModel existing = model(10L, 1L, "MiMo-V2.5-Pro", "TEXT");
        AiChannel disabledChannel = channel(1L, "MiMo主通道");
        disabledChannel.setStatus(EnabledStatus.DISABLED);
        when(modelMapper.selectById(10L)).thenReturn(existing);
        when(channelMapper.selectById(1L)).thenReturn(disabledChannel);

        assertThatThrownBy(() -> modelService.setDefault(10L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_MODEL_NOT_AVAILABLE));
    }

    @Test
    void setDefault_nonTextModel_throws() {
        AiModel existing = model(10L, 1L, "img-model", "IMAGE");
        when(modelMapper.selectById(10L)).thenReturn(existing);
        when(channelMapper.selectById(1L)).thenReturn(channel(1L, "MiMo主通道"));

        assertThatThrownBy(() -> modelService.setDefault(10L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_MODEL_OUTPUT_TEXT_REQUIRED));
    }

    @Test
    void setDefault_modelMissing_throws() {
        when(modelMapper.selectById(99L)).thenReturn(null);

        assertThatThrownBy(() -> modelService.setDefault(99L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_MODEL_NOT_FOUND));
    }

    @Test
    void deleteModel_defaultModel_throws() {
        AiModel existing = model(10L, 1L, "MiMo-V2.5-Pro", "TEXT");
        existing.setIsDefault(YesNo.YES);
        when(modelMapper.selectById(10L)).thenReturn(existing);

        assertThatThrownBy(() -> modelService.deleteModel(10L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_DEFAULT_MODEL_PROTECTED));
        verify(modelMapper, never()).deleteById(any(Serializable.class));
    }

    @Test
    void deleteModel_nonDefaultModel_deletes() {
        when(modelMapper.selectById(10L)).thenReturn(model(10L, 1L, "MiMo-V2.5", "TEXT"));
        when(modelMapper.deleteById(10L)).thenReturn(1);

        modelService.deleteModel(10L);

        verify(modelMapper).deleteById(10L);
    }

    @Test
    void testModel_delegatesToTester() {
        AiModel existing = model(10L, 1L, "MiMo-V2.5-Pro", "TEXT");
        AiChannel channel = channel(1L, "MiMo主通道");
        when(modelMapper.selectById(10L)).thenReturn(existing);
        when(channelMapper.selectById(1L)).thenReturn(channel);
        ModelTestResultVO expected = new ModelTestResultVO(true, ConnectivityCategory.SUCCESS, 12L, "HTTP 200");
        when(connectivityTester.test(existing, channel)).thenReturn(expected);

        assertThat(modelService.testModel(10L)).isSameAs(expected);
    }

    private ModelCreateRequest request(Long channelId, String modelKey) {
        return new ModelCreateRequest(channelId, modelKey, "展示名", List.of(Modality.TEXT), List.of(Modality.TEXT),
                null, null, null, null, null);
    }

    private AiModel model(long id, long channelId, String modelKey, String outputModalities) {
        AiModel model = new AiModel();
        model.setId(id);
        model.setChannelId(channelId);
        model.setModelKey(modelKey);
        model.setDisplayName("展示名");
        model.setInputModalities("TEXT");
        model.setOutputModalities(outputModalities);
        model.setTemperature(new BigDecimal("1.00"));
        model.setMaxTokens(0);
        model.setContextWindowTokens(262144);
        model.setExtParams("{}");
        model.setIsDefault(YesNo.NO);
        model.setStatus(EnabledStatus.ENABLED);
        model.setSort(0);
        return model;
    }

    private AiChannel channel(long id, String name) {
        AiChannel channel = new AiChannel();
        channel.setId(id);
        channel.setBrand("小米");
        channel.setName(name);
        channel.setProtocol(ModelProtocol.OPENAI_COMPATIBLE);
        channel.setBaseUrl("https://api.example.com/v1");
        channel.setApiKeyCipher("cipher");
        channel.setExtParams("{}");
        channel.setStatus(EnabledStatus.ENABLED);
        channel.setSort(0);
        return channel;
    }

    private ModelVO vo(long id, boolean isDefault) {
        return new ModelVO(id, 1L, "MiMo主通道", "MiMo-V2.5-Pro", "MiMo V2.5 Pro",
                List.of(Modality.TEXT), List.of(Modality.TEXT), new BigDecimal("1.00"), 0, 262144,
                Map.of(), isDefault, EnabledStatus.ENABLED.code(), 0, "", "");
    }
}
