package com.dayixia.ai.agent.service;

import com.dayixia.ai.agent.entity.AiAgent;
import com.dayixia.ai.agent.entity.AiAgentBinding;
import com.dayixia.ai.agent.entity.AiAgentModel;
import com.dayixia.ai.agent.mapper.AiAgentBindingMapper;
import com.dayixia.ai.agent.mapper.AiAgentMapper;
import com.dayixia.ai.agent.mapper.AiAgentModelMapper;
import com.dayixia.ai.channel.api.ChannelAccountCatalog;
import com.dayixia.ai.channel.api.model.ChannelAccountAvailability;
import com.dayixia.ai.modelconfig.entity.AiChannel;
import com.dayixia.ai.modelconfig.entity.AiModel;
import com.dayixia.ai.modelconfig.mapper.AiChannelMapper;
import com.dayixia.ai.modelconfig.mapper.AiModelMapper;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.common.enums.YesNo;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 渠道账号绑定命令测试（对应测试计划 2.9）。
 */
@ExtendWith(MockitoExtension.class)
class AgentBindingServiceTest {

    @Mock
    private AiAgentMapper agentMapper;
    @Mock
    private AiAgentModelMapper agentModelMapper;
    @Mock
    private AiAgentBindingMapper bindingMapper;
    @Mock
    private AiModelMapper modelMapper;
    @Mock
    private AiChannelMapper modelChannelMapper;
    @Mock
    private ChannelAccountCatalog channelAccountCatalog;

    private AgentBindingService service;

    @BeforeEach
    void setUp() {
        service = new AgentBindingService(agentMapper, agentModelMapper, bindingMapper, modelMapper,
                modelChannelMapper, channelAccountCatalog);
    }

    @Test
    void bindInsertsBindingWhenModelAndChannelAreAvailable() {
        givenAvailableAgentAndChannel();
        when(agentModelMapper.selectDefaultByAgentId(7L)).thenReturn(defaultModel(7L, 11L));
        when(modelMapper.selectById(11L)).thenReturn(model(11L, 3L, "TEXT"));
        when(modelChannelMapper.selectById(3L)).thenReturn(enabledChannel(3L));
        when(bindingMapper.selectActiveByChannelAccountId(2L)).thenReturn(List.of());

        service.bind(2L, 7L);

        verify(agentMapper).lockById(7L);
        verify(channelAccountCatalog).lockForReference(2L);
        verify(modelMapper).lockById(11L);
        verify(bindingMapper).insert(any(AiAgentBinding.class));
        verify(bindingMapper, never()).logicalDeleteByChannelAccountId(anyLong());
    }

    @Test
    void bindSameAgentIsIdempotent() {
        givenAvailableAgentAndChannel();
        when(agentModelMapper.selectDefaultByAgentId(7L)).thenReturn(defaultModel(7L, 11L));
        when(modelMapper.selectById(11L)).thenReturn(model(11L, 3L, "TEXT"));
        when(modelChannelMapper.selectById(3L)).thenReturn(enabledChannel(3L));
        AiAgentBinding existing = new AiAgentBinding();
        existing.setAgentId(7L);
        existing.setChannelAccountId(2L);
        when(bindingMapper.selectActiveByChannelAccountId(2L)).thenReturn(List.of(existing));

        service.bind(2L, 7L);

        verify(bindingMapper, never()).insert(any(AiAgentBinding.class));
        verify(bindingMapper, never()).logicalDeleteByChannelAccountId(anyLong());
    }

    @Test
    void bindOtherAgentReplacesExistingBinding() {
        givenAvailableAgentAndChannel();
        when(agentModelMapper.selectDefaultByAgentId(7L)).thenReturn(defaultModel(7L, 11L));
        when(modelMapper.selectById(11L)).thenReturn(model(11L, 3L, "TEXT"));
        when(modelChannelMapper.selectById(3L)).thenReturn(enabledChannel(3L));
        AiAgentBinding existing = new AiAgentBinding();
        existing.setAgentId(8L);
        existing.setChannelAccountId(2L);
        when(bindingMapper.selectActiveByChannelAccountId(2L)).thenReturn(List.of(existing));

        service.bind(2L, 7L);

        verify(bindingMapper).logicalDeleteByChannelAccountId(2L);
        verify(bindingMapper).insert(any(AiAgentBinding.class));
    }

    @Test
    void bindRejectsDisabledAgent() {
        when(agentMapper.selectActiveById(7L)).thenReturn(agent(7L, EnabledStatus.DISABLED));

        assertThatThrownBy(() -> service.bind(2L, 7L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_NOT_AVAILABLE));
    }

    @Test
    void bindRejectsMissingChannelAccount() {
        when(agentMapper.selectActiveById(7L)).thenReturn(agent(7L, EnabledStatus.ENABLED));
        when(channelAccountCatalog.checkAvailable(2L)).thenReturn(null);

        assertThatThrownBy(() -> service.bind(2L, 7L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CHANNEL_ACCOUNT_NOT_FOUND));
    }

    @Test
    void bindRejectsUnavailableModel() {
        givenAvailableAgentAndChannel();
        when(agentModelMapper.selectDefaultByAgentId(7L)).thenReturn(defaultModel(7L, 11L));
        when(modelMapper.selectById(11L)).thenReturn(model(11L, 3L, "IMAGE"));

        assertThatThrownBy(() -> service.bind(2L, 7L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_MODEL_UNAVAILABLE));
    }

    @Test
    void unbindLogicallyDeletesCurrentBinding() {
        when(channelAccountCatalog.checkAvailable(2L)).thenReturn(availability(2L, true));

        service.unbind(2L);

        verify(channelAccountCatalog).lockForReference(2L);
        verify(bindingMapper).logicalDeleteByChannelAccountId(2L);
    }

    @Test
    void unbindRejectsMissingChannelAccount() {
        when(channelAccountCatalog.checkAvailable(2L)).thenReturn(null);

        assertThatThrownBy(() -> service.unbind(2L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CHANNEL_ACCOUNT_NOT_FOUND));
        verify(bindingMapper, never()).logicalDeleteByChannelAccountId(anyLong());
    }

    private void givenAvailableAgentAndChannel() {
        when(agentMapper.selectActiveById(7L)).thenReturn(agent(7L, EnabledStatus.ENABLED));
        when(channelAccountCatalog.checkAvailable(2L)).thenReturn(availability(2L, true));
    }

    private AiAgent agent(Long id, EnabledStatus status) {
        AiAgent agent = new AiAgent();
        agent.setId(id);
        agent.setName("agent-" + id);
        agent.setStatus(status);
        return agent;
    }

    private ChannelAccountAvailability availability(Long id, boolean available) {
        return new ChannelAccountAvailability(id, "QQ", "bot-1", "bot-1", available ? 1 : 0, available);
    }

    private AiAgentModel defaultModel(Long agentId, Long modelId) {
        AiAgentModel model = new AiAgentModel();
        model.setId(1L);
        model.setAgentId(agentId);
        model.setModelId(modelId);
        model.setIsDefault(YesNo.YES);
        return model;
    }

    private AiModel model(Long id, Long channelId, String outputModalities) {
        AiModel model = new AiModel();
        model.setId(id);
        model.setChannelId(channelId);
        model.setOutputModalities(outputModalities);
        model.setStatus(EnabledStatus.ENABLED);
        return model;
    }

    private AiChannel enabledChannel(Long id) {
        AiChannel channel = new AiChannel();
        channel.setId(id);
        channel.setStatus(EnabledStatus.ENABLED);
        return channel;
    }
}
