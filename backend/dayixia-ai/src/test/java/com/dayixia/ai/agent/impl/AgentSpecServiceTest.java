package com.dayixia.ai.agent.impl;

import com.dayixia.ai.agent.api.model.AgentSpec;
import com.dayixia.ai.agent.entity.*;
import com.dayixia.ai.agent.mapper.*;
import com.dayixia.ai.agent.support.AgentCompactionConfigCodec;
import com.dayixia.ai.agent.support.AgentSuggestedQuestionsCodec;
import com.dayixia.ai.channel.api.ChannelAccountCatalog;
import com.dayixia.ai.channel.api.model.ChannelAccountAvailability;
import com.dayixia.ai.modelconfig.api.ModelCatalog;
import com.dayixia.ai.modelconfig.api.model.ModelAvailability;
import com.dayixia.ai.skill.api.SkillCatalog;
import com.dayixia.ai.skill.api.model.SkillCatalogItemVO;
import com.dayixia.ai.tool.ToolRegistry;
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
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * 运行时解析测试（对应测试计划 2.8）：渠道、绑定、模型与技能失效分支。
 */
@ExtendWith(MockitoExtension.class)
class AgentSpecServiceTest {

    @Mock
    private AiAgentMapper agentMapper;
    @Mock
    private AiAgentModelMapper agentModelMapper;
    @Mock
    private AiAgentSkillMapper agentSkillMapper;
    @Mock
    private AiAgentToolMapper agentToolMapper;
    @Mock
    private AiAgentBindingMapper bindingMapper;
    @Mock
    private ChannelAccountCatalog channelAccountCatalog;
    @Mock
    private ModelCatalog modelCatalog;
    @Mock
    private SkillCatalog skillCatalog;
    @Mock
    private ToolRegistry toolRegistry;
    @Mock
    private AgentSuggestedQuestionsCodec questionsCodec;
    @Mock
    private AgentCompactionConfigCodec compactionConfigCodec;

    private AgentSpecService service;

    @BeforeEach
    void setUp() {
        service = new AgentSpecService(agentMapper, agentModelMapper, agentSkillMapper, agentToolMapper,
                bindingMapper, channelAccountCatalog, modelCatalog, skillCatalog, toolRegistry, questionsCodec,
                compactionConfigCodec);
        lenient().when(questionsCodec.decode(any())).thenReturn(List.of());
        lenient().when(compactionConfigCodec.decode(any()))
                .thenReturn(com.dayixia.ai.agent.api.model.AgentCompactionConfig.defaultConfig());
    }

    @Test
    void resolveByChannelAccountIdRejectsNonPositiveId() {
        assertThatThrownBy(() -> service.resolveByChannelAccountId(0L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        assertThatThrownBy(() -> service.resolveByChannelAccountId(null))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
    }

    @Test
    void resolveByChannelAccountIdRejectsMissingAccount() {
        when(channelAccountCatalog.checkAvailable(2L)).thenReturn(null);

        assertThatThrownBy(() -> service.resolveByChannelAccountId(2L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CHANNEL_ACCOUNT_NOT_FOUND));
    }

    @Test
    void resolveByChannelAccountIdRejectsDisabledAccount() {
        when(channelAccountCatalog.checkAvailable(2L))
                .thenReturn(new ChannelAccountAvailability(2L, "QQ", "bot-1", "bot", 0, false));

        assertThatThrownBy(() -> service.resolveByChannelAccountId(2L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CHANNEL_ACCOUNT_NOT_AVAILABLE));
    }

    @Test
    void resolveByChannelAccountIdRejectsUnboundAccount() {
        when(channelAccountCatalog.checkAvailable(1L))
                .thenReturn(new ChannelAccountAvailability(1L, "PLATFORM", "platform-default", "平台", 1, true));
        when(bindingMapper.selectActiveByChannelAccountId(1L)).thenReturn(List.of());

        assertThatThrownBy(() -> service.resolveByChannelAccountId(1L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_NOT_BOUND));
    }

    @Test
    void resolveByChannelAccountIdRejectsConflictingBindings() {
        when(channelAccountCatalog.checkAvailable(1L))
                .thenReturn(new ChannelAccountAvailability(1L, "PLATFORM", "platform-default", "平台", 1, true));
        when(bindingMapper.selectActiveByChannelAccountId(1L))
                .thenReturn(List.of(binding(1L, 7L), binding(1L, 8L)));

        assertThatThrownBy(() -> service.resolveByChannelAccountId(1L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_BINDING_CONFLICT));
    }

    @Test
    void resolveByChannelAccountIdReturnsBoundAgentSpec() {
        when(channelAccountCatalog.checkAvailable(1L))
                .thenReturn(new ChannelAccountAvailability(1L, "PLATFORM", "platform-default", "平台", 1, true));
        when(bindingMapper.selectActiveByChannelAccountId(1L)).thenReturn(List.of(binding(1L, 7L)));
        givenAvailableAgentAndModel();
        when(agentSkillMapper.selectActiveByAgentId(7L)).thenReturn(List.of(skill(7L, "skill-a")));
        when(skillCatalog.listEnabled(List.of("skill-a")))
                .thenReturn(List.of(new SkillCatalogItemVO("skill-a", "desc")));
        when(agentToolMapper.selectActiveByAgentId(7L)).thenReturn(List.of(tool(7L, "read_file")));
        when(toolRegistry.findKnown(List.of("read_file"))).thenReturn(List.of("read_file"));

        AgentSpec spec = service.resolveByChannelAccountId(1L);

        assertThat(spec.agentId()).isEqualTo(7L);
        assertThat(spec.modelId()).isEqualTo(11L);
        assertThat(spec.modelName()).isEqualTo("m");
        assertThat(spec.skillNames()).containsExactly("skill-a");
        assertThat(spec.toolKeys()).containsExactly("read_file");
    }

    @Test
    void resolveRejectsDisabledAgent() {
        when(agentMapper.selectActiveById(7L)).thenReturn(agent(7L, EnabledStatus.DISABLED));

        assertThatThrownBy(() -> service.resolve(7L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_NOT_AVAILABLE));
    }

    @Test
    void resolveRejectsUnavailableModel() {
        when(agentMapper.selectActiveById(7L)).thenReturn(agent(7L, EnabledStatus.ENABLED));
        when(agentModelMapper.selectDefaultByAgentId(7L)).thenReturn(defaultModel(7L, 11L));
        when(modelCatalog.checkAvailable(11L)).thenReturn(new ModelAvailability(11L, "m", true, false, true));

        assertThatThrownBy(() -> service.resolve(7L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_MODEL_UNAVAILABLE));
    }

    @Test
    void resolveRejectsWhenAllMountedSkillsAreUnavailable() {
        givenAvailableAgentAndModel();
        when(agentSkillMapper.selectActiveByAgentId(7L)).thenReturn(List.of(skill(7L, "skill-a")));
        when(skillCatalog.listEnabled(List.of("skill-a"))).thenReturn(List.of());

        assertThatThrownBy(() -> service.resolve(7L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_SKILL_ALL_UNAVAILABLE));
    }

    @Test
    void resolveFiltersPartiallyUnavailableSkills() {
        givenAvailableAgentAndModel();
        when(agentSkillMapper.selectActiveByAgentId(7L))
                .thenReturn(List.of(skill(7L, "skill-a"), skill(7L, "skill-b")));
        when(skillCatalog.listEnabled(List.of("skill-a", "skill-b")))
                .thenReturn(List.of(new SkillCatalogItemVO("skill-b", "desc")));
        when(agentToolMapper.selectActiveByAgentId(7L)).thenReturn(List.of(tool(7L, "read_file")));
        when(toolRegistry.findKnown(List.of("read_file"))).thenReturn(List.of("read_file"));

        AgentSpec spec = service.resolve(7L);

        assertThat(spec.skillNames()).containsExactly("skill-b");
        assertThat(spec.toolKeys()).containsExactly("read_file");
        assertThat(spec.modelId()).isEqualTo(11L);
        assertThat(spec.knowledgeBaseIds()).isEmpty();
    }

    @Test
    void resolveReturnsEmptySkillsWhenNothingMounted() {
        givenAvailableAgentAndModel();
        when(agentSkillMapper.selectActiveByAgentId(7L)).thenReturn(List.of());
        when(agentToolMapper.selectActiveByAgentId(7L)).thenReturn(List.of());
        when(toolRegistry.findKnown(anyList())).thenReturn(List.of());

        AgentSpec spec = service.resolve(7L);

        assertThat(spec.skillNames()).isEmpty();
        assertThat(spec.name()).isEqualTo("agent-7");
    }

    private void givenAvailableAgentAndModel() {
        when(agentMapper.selectActiveById(7L)).thenReturn(agent(7L, EnabledStatus.ENABLED));
        when(agentModelMapper.selectDefaultByAgentId(7L)).thenReturn(defaultModel(7L, 11L));
        when(modelCatalog.checkAvailable(11L)).thenReturn(new ModelAvailability(11L, "m", true, true, true));
    }

    private AiAgent agent(Long id, EnabledStatus status) {
        AiAgent agent = new AiAgent();
        agent.setId(id);
        agent.setName("agent-" + id);
        agent.setSystemPrompt("prompt");
        agent.setWelcomeMessage("hi");
        agent.setSuggestedQuestions("[]");
        agent.setStatus(status);
        return agent;
    }

    private AiAgentModel defaultModel(Long agentId, Long modelId) {
        AiAgentModel model = new AiAgentModel();
        model.setId(1L);
        model.setAgentId(agentId);
        model.setModelId(modelId);
        model.setIsDefault(YesNo.YES);
        return model;
    }

    private AiAgentSkill skill(Long agentId, String name) {
        AiAgentSkill skill = new AiAgentSkill();
        skill.setAgentId(agentId);
        skill.setSkillId((long) name.hashCode());
        skill.setSkillName(name);
        return skill;
    }

    private AiAgentTool tool(Long agentId, String key) {
        AiAgentTool tool = new AiAgentTool();
        tool.setAgentId(agentId);
        tool.setToolKey(key);
        return tool;
    }

    private AiAgentBinding binding(Long channelAccountId, Long agentId) {
        AiAgentBinding binding = new AiAgentBinding();
        binding.setChannelAccountId(channelAccountId);
        binding.setAgentId(agentId);
        return binding;
    }
}
