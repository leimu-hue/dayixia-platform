package com.dayixia.ai.agent.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.dayixia.ai.agent.api.model.AgentBasicUpdateRequest;
import com.dayixia.ai.agent.api.model.AgentCompactionConfig;
import com.dayixia.ai.agent.api.model.AgentCompactionUpdateRequest;
import com.dayixia.ai.agent.api.model.AgentCreateRequest;
import com.dayixia.ai.agent.api.model.AgentModelsUpdateRequest;
import com.dayixia.ai.agent.api.model.AgentPromptUpdateRequest;
import jakarta.validation.Validation;
import com.dayixia.ai.agent.api.model.AgentPageQuery;
import com.dayixia.ai.agent.api.enums.CompactionMode;
import com.dayixia.ai.agent.api.enums.CompactionTriggerType;
import com.dayixia.ai.agent.converter.AgentConverter;
import com.dayixia.ai.agent.entity.AiAgent;
import com.dayixia.ai.agent.entity.AiAgentModel;
import com.dayixia.ai.agent.mapper.*;
import com.dayixia.ai.agent.support.AgentCompactionConfigCodec;
import com.dayixia.ai.agent.support.AgentSuggestedQuestionsCodec;
import com.dayixia.ai.modelconfig.api.ModelCatalog;
import com.dayixia.ai.modelconfig.api.model.ModelAvailability;
import com.dayixia.ai.skill.api.SkillAvailabilityChecker;
import com.dayixia.ai.tool.ToolRegistry;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.common.enums.YesNo;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.common.i18n.MessageHelper;
import com.dayixia.common.i18n.MessageKeys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 智能体管理测试（对应测试计划 2.1–2.5）：模型 / 技能 / 工具校验与渠道绑定保护。
 */
@ExtendWith(MockitoExtension.class)
class AgentServiceTest {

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
    private ModelCatalog modelCatalog;
    @Mock
    private SkillAvailabilityChecker skillAvailabilityChecker;
    @Mock
    private ToolRegistry toolRegistry;
    @Mock
    private AgentSuggestedQuestionsCodec questionsCodec;
    @Mock
    private AgentConverter converter;
    @Mock
    private MessageHelper messageHelper;

    private AgentCompactionConfigCodec compactionConfigCodec;
    private AgentService service;

    @BeforeEach
    void setUp() {
        compactionConfigCodec = new AgentCompactionConfigCodec(JsonMapper.builder().build());
        service = new AgentService(agentMapper, agentModelMapper, agentSkillMapper, agentToolMapper, bindingMapper,
                modelCatalog, skillAvailabilityChecker, toolRegistry, questionsCodec, compactionConfigCodec,
                converter, messageHelper);
        lenient().when(questionsCodec.normalize(any())).thenReturn("[]");
    }

    @Test
    void createRejectsMissingDefaultModelBeforeWriting() {
        assertThatThrownBy(() -> service.create(request(List.of(3L, 2L), 9L, List.of(), List.of())))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_DEFAULT_MODEL_INVALID));
        verify(agentMapper, never()).insert(any(AiAgent.class));
    }

    @Test
    void createRejectsUnavailableModel() {
        when(modelCatalog.checkAvailability(List.of(3L)))
                .thenReturn(Map.of(3L, new ModelAvailability(3L, "m", true, true, false)));

        assertThatThrownBy(() -> service.create(request(List.of(3L), 3L, List.of(), List.of())))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_MODEL_UNAVAILABLE));
        verify(modelCatalog).lockForReference(3L);
        verify(agentMapper, never()).insert(any(AiAgent.class));
    }

    @Test
    void createRejectsUnavailableSkill() {
        when(modelCatalog.checkAvailability(List.of(3L))).thenReturn(Map.of(3L, availableModel(3L)));
        when(skillAvailabilityChecker.checkByIds(List.of(5L))).thenReturn(Map.of());

        assertThatThrownBy(() -> service.create(request(List.of(3L), 3L, List.of(5L), List.of())))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_SKILL_NOT_AVAILABLE));
        verify(agentMapper, never()).insert(any(AiAgent.class));
    }

    @Test
    void createRejectsPartialToolGroup() {
        when(modelCatalog.checkAvailability(List.of(3L))).thenReturn(Map.of(3L, availableModel(3L)));
        when(toolRegistry.validateSelection(List.of("skill")))
                .thenThrow(new BusinessException(ErrorCode.AGENT_TOOL_GROUP_INCOMPLETE, "skill"));

        assertThatThrownBy(() -> service.create(request(List.of(3L), 3L, List.of(), List.of("skill"))))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_TOOL_GROUP_INCOMPLETE));
        verify(agentMapper, never()).insert(any(AiAgent.class));
    }

    @Test
    void createRejectsDuplicateName() {
        when(agentMapper.existsByName("代码助手", null)).thenReturn(true);

        assertThatThrownBy(() -> service.create(request(List.of(3L), 3L, List.of(), List.of())))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_NAME_EXISTS));
        verify(agentMapper, never()).insert(any(AiAgent.class));
    }

    @Test
    void createRejectsOversizedPromptByBeanValidation() {
        String prompt = "a".repeat(AgentPromptUpdateRequest.MAX_SYSTEM_PROMPT_BYTES + 1);
        AgentCreateRequest request = new AgentCreateRequest("name", "", "", prompt, List.of(3L), 3L,
                List.of(), List.of(), "", List.of(), 0);

        assertThat(Validation.buildDefaultValidatorFactory().getValidator().validate(request)).isNotEmpty();
        verify(agentMapper, never()).insert(any(AiAgent.class));
    }

    @Test
    void pageUsesLocalizedDeletedModelName() {
        AiAgent agent = agent(7L, EnabledStatus.ENABLED);
        AiAgentModel model = new AiAgentModel();
        model.setAgentId(7L);
        model.setModelId(99L);
        model.setIsDefault(YesNo.YES);
        Page<AiAgent> page = new Page<>(1, 10);
        page.setRecords(List.of(agent));
        page.setTotal(1);
        when(agentMapper.selectPageByCondition(any(), any(), any())).thenReturn(page);
        when(agentModelMapper.selectActiveByAgentIds(any())).thenReturn(List.of(model));
        when(modelCatalog.findDisplayNames(any())).thenReturn(Map.of());
        when(modelCatalog.findChannelNames(any())).thenReturn(Map.of());
        when(agentSkillMapper.selectActiveByAgentIds(any())).thenReturn(List.of());
        when(agentToolMapper.selectActiveByAgentIds(any())).thenReturn(List.of());
        when(bindingMapper.selectBoundAgentIds(any())).thenReturn(List.of());
        when(messageHelper.get(MessageKeys.AGENT_MODEL_DELETED)).thenReturn("Deleted");

        service.page(new AgentPageQuery(null, null, null, null));

        verify(converter).toVO(eq(agent), eq(99L), eq("Deleted"), eq(""), eq(1), eq(0), eq(0), eq(false));
    }

    @Test
    void changeStatusRejectsBoundAgent() {
        when(agentMapper.selectActiveById(7L)).thenReturn(agent(7L, EnabledStatus.ENABLED));
        when(bindingMapper.countActiveByAgentId(7L)).thenReturn(1L);

        assertThatThrownBy(() -> service.changeStatus(7L, EnabledStatus.DISABLED.code()))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_CHANNEL_BOUND_PROTECTED));
        verify(agentMapper).lockById(7L);
        verify(agentMapper, never()).updateById(any(AiAgent.class));
    }

    @Test
    void deleteRejectsBoundAgent() {
        when(agentMapper.selectActiveById(7L)).thenReturn(agent(7L, EnabledStatus.ENABLED));
        when(bindingMapper.countActiveByAgentId(7L)).thenReturn(1L);

        assertThatThrownBy(() -> service.delete(7L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_CHANNEL_BOUND_PROTECTED));
        verify(agentMapper, never()).deleteById(anyLong());
    }

    @Test
    void updateBasicRejectsDuplicateName() {
        when(agentMapper.selectActiveById(7L)).thenReturn(agent(7L, EnabledStatus.ENABLED));
        when(agentMapper.existsByName("新名字", 7L)).thenReturn(true);

        assertThatThrownBy(() -> service.updateBasic(7L, new AgentBasicUpdateRequest("新名字", "", "", 0)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_NAME_EXISTS));
        verify(agentMapper, never()).updateById(any(AiAgent.class));
    }

    @Test
    void changeStatusRejectsUnknownStatusCode() {
        assertThatThrownBy(() -> service.changeStatus(7L, 5))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
    }

    @Test
    void updateCompactionRejectsModelSummaryWithoutPrompt() {
        assertThatThrownBy(() -> service.updateCompaction(7L, new AgentCompactionUpdateRequest(
                CompactionTriggerType.TOKEN_COUNT, 24000, CompactionMode.MODEL_SUMMARY, 40, "  ")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        verify(agentMapper, never()).updateById(any(AiAgent.class));
    }

    @Test
    void updateCompactionRejectsContextPercentWhenDefaultModelHasNoContext() {
        when(agentMapper.selectActiveById(7L)).thenReturn(agent(7L, EnabledStatus.ENABLED));
        AiAgentModel defaultModel = new AiAgentModel();
        defaultModel.setAgentId(7L);
        defaultModel.setModelId(3L);
        defaultModel.setIsDefault(YesNo.YES);
        when(agentModelMapper.selectDefaultByAgentId(7L)).thenReturn(defaultModel);
        when(modelCatalog.checkAvailable(3L)).thenReturn(availableModel(3L));
        when(modelCatalog.findContextWindowTokens(3L)).thenReturn(0);

        assertThatThrownBy(() -> service.updateCompaction(7L, new AgentCompactionUpdateRequest(
                CompactionTriggerType.CONTEXT_PERCENT, 80, CompactionMode.WINDOW, 40, "")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_COMPACTION_CONTEXT_REQUIRED));
        verify(agentMapper, never()).updateById(any(AiAgent.class));
    }

    @Test
    void updateCompactionRejectsUnavailableDefaultModel() {
        when(agentMapper.selectActiveById(7L)).thenReturn(agent(7L, EnabledStatus.ENABLED));
        AiAgentModel defaultModel = new AiAgentModel();
        defaultModel.setAgentId(7L);
        defaultModel.setModelId(3L);
        defaultModel.setIsDefault(YesNo.YES);
        when(agentModelMapper.selectDefaultByAgentId(7L)).thenReturn(defaultModel);
        when(modelCatalog.checkAvailable(3L)).thenReturn(new ModelAvailability(3L, "m", true, false, true));

        assertThatThrownBy(() -> service.updateCompaction(7L, new AgentCompactionUpdateRequest(
                CompactionTriggerType.TOKEN_COUNT, 24000, CompactionMode.WINDOW, 40, "")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_MODEL_UNAVAILABLE));
        verify(agentMapper, never()).updateById(any(AiAgent.class));
    }

    @Test
    void updateModelsRejectsContextPercentCompactionWhenNewDefaultModelHasNoContext() {
        AiAgent existing = agent(7L, EnabledStatus.ENABLED);
        existing.setCompactionConfig(compactionConfigCodec.encode(new AgentCompactionConfig(
                CompactionTriggerType.CONTEXT_PERCENT, 80, CompactionMode.WINDOW, 40, "")));
        when(agentMapper.selectActiveById(7L)).thenReturn(existing);
        when(modelCatalog.checkAvailability(List.of(3L))).thenReturn(Map.of(3L, availableModel(3L)));
        when(modelCatalog.findContextWindowTokens(3L)).thenReturn(0);

        assertThatThrownBy(() -> service.updateModels(7L, new AgentModelsUpdateRequest(List.of(3L), 3L)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_COMPACTION_CONTEXT_REQUIRED));
        verify(agentModelMapper, never()).logicalDeleteByAgentId(anyLong());
        verify(agentModelMapper, never()).insert(any(AiAgentModel.class));
    }

    private AgentCreateRequest request(List<Long> modelIds, Long defaultModelId, List<Long> skillIds,
                                       List<String> toolKeys) {
        return new AgentCreateRequest("代码助手", "描述", "code", "你是代码助手。", modelIds, defaultModelId,
                skillIds, toolKeys, "你好", List.of("帮我读取 README"), 0);
    }

    private ModelAvailability availableModel(Long id) {
        return new ModelAvailability(id, "model-" + id, true, true, true);
    }

    private AiAgent agent(Long id, EnabledStatus status) {
        AiAgent agent = new AiAgent();
        agent.setId(id);
        agent.setName("agent-" + id);
        agent.setStatus(status);
        return agent;
    }
}
