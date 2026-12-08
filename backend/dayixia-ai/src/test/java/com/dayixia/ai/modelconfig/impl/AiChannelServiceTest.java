package com.dayixia.ai.modelconfig.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import com.dayixia.ai.modelconfig.api.enums.ModelProtocol;
import com.dayixia.ai.modelconfig.api.model.ChannelCreateRequest;
import com.dayixia.ai.modelconfig.api.model.ChannelUpdateRequest;
import com.dayixia.ai.modelconfig.api.model.ChannelVO;
import com.dayixia.ai.modelconfig.converter.AiChannelConverter;
import com.dayixia.ai.modelconfig.crypto.ApiKeyCipher;
import com.dayixia.ai.modelconfig.entity.AiChannel;
import com.dayixia.ai.modelconfig.impl.support.ExtParamsCodec;
import com.dayixia.ai.modelconfig.mapper.AiChannelMapper;
import com.dayixia.ai.modelconfig.mapper.AiModelMapper;
import com.dayixia.common.BusinessException;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.common.ErrorCode;

/**
 * 通道管理行为测试（对应测试计划 2.1）。
 */
@ExtendWith(MockitoExtension.class)
class AiChannelServiceTest {

    @Mock
    private AiChannelMapper channelMapper;
    @Mock
    private AiModelMapper modelMapper;
    @Mock
    private AiChannelConverter channelConverter;
    @Mock
    private ApiKeyCipher apiKeyCipher;
    @Mock
    private ExtParamsCodec extParamsCodec;

    private AiChannelService channelService;

    @BeforeEach
    void setUp() {
        channelService = new AiChannelService(channelMapper, modelMapper, channelConverter, apiKeyCipher,
                extParamsCodec);
    }

    @Test
    void listChannels_masksKeyAndCountsModels() {
        AiChannel first = channel(1L, "MiMo主通道", "cipher-1");
        AiChannel second = channel(2L, "OpenAI通道", "cipher-2");
        when(channelMapper.selectAllOrdered()).thenReturn(List.of(first, second));
        when(apiKeyCipher.mask("cipher-1")).thenReturn("****0001");
        when(apiKeyCipher.mask("cipher-2")).thenReturn("****0002");
        when(modelMapper.countByChannelIds(List.of(1L, 2L))).thenReturn(Map.of(1L, 2, 2L, 0));
        ChannelVO firstVO = vo(1L);
        ChannelVO secondVO = vo(2L);
        when(channelConverter.toVO(first, "****0001", true, 2)).thenReturn(firstVO);
        when(channelConverter.toVO(second, "****0002", true, 0)).thenReturn(secondVO);

        assertThat(channelService.listChannels()).containsExactly(firstVO, secondVO);
        verify(modelMapper).countByChannelIds(List.of(1L, 2L));
        verify(modelMapper, never()).countByChannelId(any());
    }

    @Test
    void listChannels_maskFailure_throwsSystemBusy() {
        AiChannel channel = channel(1L, "MiMo主通道", "broken-cipher");
        when(channelMapper.selectAllOrdered()).thenReturn(List.of(channel));
        when(apiKeyCipher.mask("broken-cipher")).thenThrow(new IllegalStateException("decrypt failed"));

        assertThatThrownBy(() -> channelService.listChannels())
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SYSTEM_BUSY));
    }

    @Test
    void createChannel_encryptsKeyAndNormalizesBaseUrl() {
        ChannelCreateRequest request = new ChannelCreateRequest("小米", "MiMo主通道", ModelProtocol.OPENAI_COMPATIBLE,
                " https://api.example.com/v1/ ", "sk-plain", Map.of("apiVersion", "2024-06-01"), null);
        when(channelMapper.selectByName("MiMo主通道")).thenReturn(null);
        when(extParamsCodec.normalizeForChannel(request.extParams())).thenReturn("{\"apiVersion\":\"2024-06-01\"}");
        when(apiKeyCipher.encrypt("sk-plain")).thenReturn("cipher");
        when(channelMapper.insert(any(AiChannel.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, AiChannel.class).setId(9L);
            return 1;
        });
        when(apiKeyCipher.mask("cipher")).thenReturn("****lain");
        ChannelVO created = vo(9L);
        when(channelConverter.toVO(any(AiChannel.class), eq("****lain"), eq(true), eq(0))).thenReturn(created);

        assertThat(channelService.createChannel(request)).isSameAs(created);

        ArgumentCaptor<AiChannel> captor = ArgumentCaptor.forClass(AiChannel.class);
        verify(channelMapper).insert(captor.capture());
        AiChannel inserted = captor.getValue();
        assertThat(inserted.getBrand()).isEqualTo("小米");
        assertThat(inserted.getName()).isEqualTo("MiMo主通道");
        assertThat(inserted.getProtocol()).isEqualTo(ModelProtocol.OPENAI_COMPATIBLE);
        assertThat(inserted.getBaseUrl()).isEqualTo("https://api.example.com/v1");
        assertThat(inserted.getApiKeyCipher()).isEqualTo("cipher");
        assertThat(inserted.getExtParams()).isEqualTo("{\"apiVersion\":\"2024-06-01\"}");
        assertThat(inserted.getStatus()).isEqualTo(EnabledStatus.ENABLED);
        assertThat(inserted.getSort()).isZero();
    }

    @Test
    void createChannel_duplicateName_throws() {
        ChannelCreateRequest request = request("MiMo主通道", null);
        when(channelMapper.selectByName("MiMo主通道")).thenReturn(channel(1L, "MiMo主通道", "cipher"));

        assertThatThrownBy(() -> channelService.createChannel(request))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_CHANNEL_NAME_EXISTS));
        verify(channelMapper, never()).insert(any(AiChannel.class));
    }

    @Test
    void createChannel_duplicateKeyRace_throwsNameExists() {
        ChannelCreateRequest request = request("MiMo主通道", null);
        when(channelMapper.selectByName("MiMo主通道")).thenReturn(null);
        when(extParamsCodec.normalizeForChannel(null)).thenReturn("{}");
        when(apiKeyCipher.encrypt("sk-plain")).thenReturn("cipher");
        when(channelMapper.insert(any(AiChannel.class)))
                .thenThrow(new DuplicateKeyException("uk_ai_channel_name"));

        assertThatThrownBy(() -> channelService.createChannel(request))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_CHANNEL_NAME_EXISTS));
    }

    @Test
    void updateChannel_blankApiKey_keepsOriginalCipher() {
        AiChannel existing = channel(5L, "MiMo主通道", "old-cipher");
        when(channelMapper.selectById(5L)).thenReturn(existing);
        when(channelMapper.updateById(any(AiChannel.class))).thenReturn(1);
        when(apiKeyCipher.mask("old-cipher")).thenReturn("****lder");
        when(modelMapper.countByChannelId(5L)).thenReturn(2);
        ChannelVO updated = vo(5L);
        when(channelConverter.toVO(any(AiChannel.class), eq("****lder"), eq(true), eq(2))).thenReturn(updated);
        ChannelUpdateRequest request = new ChannelUpdateRequest("小米", "MiMo主通道", ModelProtocol.OPENAI_COMPATIBLE,
                "https://api.example.com/v1", "", null, 10);

        assertThat(channelService.updateChannel(5L, request)).isSameAs(updated);

        ArgumentCaptor<AiChannel> captor = ArgumentCaptor.forClass(AiChannel.class);
        verify(channelMapper).updateById(captor.capture());
        assertThat(captor.getValue().getApiKeyCipher()).isNull();
        assertThat(captor.getValue().getExtParams()).isNull();
        assertThat(captor.getValue().getSort()).isEqualTo(10);
        verify(apiKeyCipher, never()).encrypt(anyString());
    }

    @Test
    void updateChannel_newApiKey_encryptsAndEmptyExtParamsClears() {
        AiChannel existing = channel(5L, "MiMo主通道", "old-cipher");
        when(channelMapper.selectById(5L)).thenReturn(existing);
        when(apiKeyCipher.encrypt("sk-new")).thenReturn("new-cipher");
        when(extParamsCodec.normalizeForChannel(Map.of())).thenReturn("{}");
        when(channelMapper.updateById(any(AiChannel.class))).thenReturn(1);
        when(apiKeyCipher.mask("old-cipher")).thenReturn("****lder");
        when(modelMapper.countByChannelId(5L)).thenReturn(0);
        when(channelConverter.toVO(any(AiChannel.class), anyString(), anyBoolean(), anyInt())).thenReturn(vo(5L));
        ChannelUpdateRequest request = new ChannelUpdateRequest("小米", "MiMo主通道", ModelProtocol.OPENAI_COMPATIBLE,
                "https://api.example.com/v1", "sk-new", Map.of(), 0);

        channelService.updateChannel(5L, request);

        ArgumentCaptor<AiChannel> captor = ArgumentCaptor.forClass(AiChannel.class);
        verify(channelMapper).updateById(captor.capture());
        assertThat(captor.getValue().getApiKeyCipher()).isEqualTo("new-cipher");
        assertThat(captor.getValue().getExtParams()).isEqualTo("{}");
    }

    @Test
    void updateChannel_concurrentlyDeleted_throwsNotFound() {
        AiChannel existing = channel(5L, "MiMo主通道", "old-cipher");
        when(channelMapper.selectById(5L)).thenReturn(existing, (AiChannel) null);
        when(channelMapper.updateById(any(AiChannel.class))).thenReturn(1);
        ChannelUpdateRequest request = new ChannelUpdateRequest("小米", "MiMo主通道", ModelProtocol.OPENAI_COMPATIBLE,
                "https://api.example.com/v1", "", null, 0);

        assertThatThrownBy(() -> channelService.updateChannel(5L, request))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_CHANNEL_NOT_FOUND));
    }

    @Test
    void updateChannel_nameTakenByAnother_throws() {
        AiChannel existing = channel(5L, "旧名称", "old-cipher");
        when(channelMapper.selectById(5L)).thenReturn(existing);
        when(channelMapper.selectByName("新名称")).thenReturn(channel(6L, "新名称", "other"));
        ChannelUpdateRequest request = new ChannelUpdateRequest("小米", "新名称", ModelProtocol.OPENAI_COMPATIBLE,
                "https://api.example.com/v1", "", null, 0);

        assertThatThrownBy(() -> channelService.updateChannel(5L, request))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_CHANNEL_NAME_EXISTS));
        verify(channelMapper, never()).updateById(any(AiChannel.class));
    }

    @Test
    void updateChannel_notFound_throws() {
        when(channelMapper.selectById(99L)).thenReturn(null);

        assertThatThrownBy(() -> channelService.updateChannel(99L,
                new ChannelUpdateRequest("小米", "通道", ModelProtocol.OPENAI_COMPATIBLE,
                        "https://api.example.com/v1", "", null, 0)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_CHANNEL_NOT_FOUND));
    }

    @Test
    void changeStatus_disableWithDefaultModel_throws() {
        when(channelMapper.selectById(1L)).thenReturn(channel(1L, "MiMo主通道", "cipher"));
        when(modelMapper.countDefaultByChannelId(1L)).thenReturn(1L);

        assertThatThrownBy(() -> channelService.changeStatus(1L, EnabledStatus.DISABLED.code()))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_CHANNEL_HAS_DEFAULT_MODEL));
        verify(channelMapper, never()).updateById(any(AiChannel.class));
    }

    @Test
    void changeStatus_invalidStatus_throws() {
        assertThatThrownBy(() -> channelService.changeStatus(1L, 2))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        assertThatThrownBy(() -> channelService.changeStatus(1L, null))
                .isInstanceOf(BusinessException.class);
        verify(channelMapper, never()).selectById(any());
    }

    @Test
    void changeStatus_notFound_throws() {
        when(channelMapper.selectById(99L)).thenReturn(null);

        assertThatThrownBy(() -> channelService.changeStatus(99L, EnabledStatus.ENABLED.code()))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_CHANNEL_NOT_FOUND));
    }

    @Test
    void deleteChannel_notEmpty_throws() {
        when(channelMapper.selectById(1L)).thenReturn(channel(1L, "MiMo主通道", "cipher"));
        when(modelMapper.countByChannelId(1L)).thenReturn(1);

        assertThatThrownBy(() -> channelService.deleteChannel(1L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_CHANNEL_NOT_EMPTY));
        verify(channelMapper, never()).deleteById(any(java.io.Serializable.class));
    }

    @Test
    void deleteChannel_empty_deletes() {
        when(channelMapper.selectById(1L)).thenReturn(channel(1L, "MiMo主通道", "cipher"));
        when(modelMapper.countByChannelId(1L)).thenReturn(0);
        when(channelMapper.deleteById(1L)).thenReturn(1);

        channelService.deleteChannel(1L);

        verify(channelMapper).deleteById(1L);
    }

    @Test
    void deleteChannel_notFound_throws() {
        when(channelMapper.selectById(99L)).thenReturn(null);

        assertThatThrownBy(() -> channelService.deleteChannel(99L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_CHANNEL_NOT_FOUND));
    }

    private ChannelCreateRequest request(String name, Map<String, Object> extParams) {
        return new ChannelCreateRequest("小米", name, ModelProtocol.OPENAI_COMPATIBLE,
                "https://api.example.com/v1", "sk-plain", extParams, 0);
    }

    private AiChannel channel(long id, String name, String cipher) {
        AiChannel channel = new AiChannel();
        channel.setId(id);
        channel.setBrand("小米");
        channel.setName(name);
        channel.setProtocol(ModelProtocol.OPENAI_COMPATIBLE);
        channel.setBaseUrl("https://api.example.com/v1");
        channel.setApiKeyCipher(cipher);
        channel.setExtParams("{}");
        channel.setStatus(EnabledStatus.ENABLED);
        channel.setSort(0);
        return channel;
    }

    private ChannelVO vo(long id) {
        return new ChannelVO(id, "小米", "MiMo主通道", "OPENAI_COMPATIBLE", "https://api.example.com/v1",
                "****lder", true, Map.of(), EnabledStatus.ENABLED.code(), 0, 0, "", "");
    }
}
