package com.dayixia.ai.agent.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.dayixia.ai.agent.api.enums.CompactionTriggerType;
import com.dayixia.ai.agent.api.model.*;
import com.dayixia.ai.agent.converter.AgentConverter;
import com.dayixia.ai.agent.entity.AiAgent;
import com.dayixia.ai.agent.entity.AiAgentModel;
import com.dayixia.ai.agent.entity.AiAgentSkill;
import com.dayixia.ai.agent.entity.AiAgentTool;
import com.dayixia.ai.agent.mapper.*;
import com.dayixia.ai.agent.support.AgentCompactionConfigCodec;
import com.dayixia.ai.agent.support.AgentSuggestedQuestionsCodec;
import com.dayixia.ai.modelconfig.api.ModelCatalog;
import com.dayixia.ai.modelconfig.api.model.ModelAvailability;
import com.dayixia.ai.skill.api.SkillAvailabilityChecker;
import com.dayixia.ai.skill.api.model.SkillAvailability;
import com.dayixia.ai.tool.ToolRegistry;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.PageParams;
import com.dayixia.common.PageResult;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.common.enums.YesNo;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.common.i18n.MessageHelper;
import com.dayixia.common.i18n.MessageKeys;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 智能体管理：分页、详情、创建、分段编辑、启停与逻辑删除。
 *
 * <p>模型、技能、工具关系整体替换，主表与关系表在同一事务内写入；
 * 引用锁顺序固定为「智能体 → 模型 → 技能（ID 升序）」。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentService {

    static final int MAX_NAME_LENGTH = 64;
    static final int MAX_DESCRIPTION_LENGTH = 512;
    static final int MAX_ICON_LENGTH = 64;
    static final int MAX_PROMPT_BYTES = 16 * 1024;
    static final int MAX_WELCOME_LENGTH = 2048;
    static final int MAX_SORT = 9999;

    private final AiAgentMapper agentMapper;
    private final AiAgentModelMapper agentModelMapper;
    private final AiAgentSkillMapper agentSkillMapper;
    private final AiAgentToolMapper agentToolMapper;
    private final AiAgentBindingMapper bindingMapper;
    private final ModelCatalog modelCatalog;
    private final SkillAvailabilityChecker skillAvailabilityChecker;
    private final ToolRegistry toolRegistry;
    private final AgentSuggestedQuestionsCodec questionsCodec;
    private final AgentCompactionConfigCodec compactionConfigCodec;
    private final AgentConverter converter;
    private final MessageHelper messageHelper;

    /**
     * 分页查询智能体摘要，支持关键字与状态筛选。
     *
     * @param query 查询条件（分页口径见 {@link PageParams#normalize(Integer, Integer)}）
     * @return 分页结果
     */
    @Transactional(readOnly = true)
    public PageResult<AgentVO> page(AgentPageQuery query) {
        PageParams params = PageParams.normalize(query.page(), query.size());
        EnabledStatus status = EnabledStatus.ofCodeOrThrow(query.status(), "status");
        IPage<AiAgent> result = agentMapper.selectPageByCondition(new Page<>(params.page(), params.size()),
                query.keyword(), status);
        List<AiAgent> agents = result.getRecords();
        if (agents.isEmpty()) {
            return new PageResult<>(result.getTotal(), params.page(), params.size(), List.of());
        }
        Set<Long> agentIds = agents.stream().map(AiAgent::getId).collect(Collectors.toCollection(LinkedHashSet::new));
        Map<Long, List<AiAgentModel>> modelsByAgent = agentModelMapper.selectActiveByAgentIds(agentIds).stream()
                .collect(Collectors.groupingBy(AiAgentModel::getAgentId));
        Map<Long, Long> modelCounts = new HashMap<>();
        Map<Long, Long> defaultModelIds = new HashMap<>();
        for (Map.Entry<Long, List<AiAgentModel>> entry : modelsByAgent.entrySet()) {
            modelCounts.put(entry.getKey(), (long) entry.getValue().size());
            entry.getValue().stream()
                    .filter(row -> row.getIsDefault() != null && row.getIsDefault().isYes())
                    .findFirst()
                    .ifPresent(row -> defaultModelIds.put(entry.getKey(), row.getModelId()));
        }
        Map<Long, String> modelNames = modelCatalog.findDisplayNames(defaultModelIds.values());
        Map<Long, String> modelChannelNames = modelCatalog.findChannelNames(defaultModelIds.values());
        Map<Long, Long> skillCounts = agentSkillMapper.selectActiveByAgentIds(agentIds).stream()
                .collect(Collectors.groupingBy(AiAgentSkill::getAgentId, Collectors.counting()));
        Map<Long, Long> toolCounts = agentToolMapper.selectActiveByAgentIds(agentIds).stream()
                .collect(Collectors.groupingBy(AiAgentTool::getAgentId, Collectors.counting()));
        Set<Long> boundAgentIds = new HashSet<>(bindingMapper.selectBoundAgentIds(agentIds));
        String deletedModelName = deletedModelName();
        List<AgentVO> list = agents.stream()
                .map(agent -> {
                    Long modelId = defaultModelIds.get(agent.getId());
                    String modelName = modelId == null ? ""
                            : modelNames.getOrDefault(modelId, deletedModelName);
                    String modelChannelName = modelId == null ? ""
                            : modelChannelNames.getOrDefault(modelId, "");
                    return converter.toVO(agent, modelId, modelName, modelChannelName,
                            modelCounts.getOrDefault(agent.getId(), 0L).intValue(),
                            skillCounts.getOrDefault(agent.getId(), 0L).intValue(),
                            toolCounts.getOrDefault(agent.getId(), 0L).intValue(),
                            boundAgentIds.contains(agent.getId()));
                })
                .toList();
        return new PageResult<>(result.getTotal(), params.page(), params.size(), list);
    }

    /**
     * 查询智能体详情。
     *
     * @param id 智能体 ID
     * @return 智能体详情
     * @throws BusinessException 智能体不存在
     */
    @Transactional(readOnly = true)
    public AgentDetailVO detail(Long id) {
        AiAgent agent = requireAgent(id);
        List<AiAgentModel> modelRows = agentModelMapper.selectActiveByAgentId(id);
        List<Long> modelIds = modelRows.stream().map(AiAgentModel::getModelId).toList();
        Map<Long, String> modelNames = modelCatalog.findDisplayNames(modelIds);
        Map<Long, String> modelChannelNames = modelCatalog.findChannelNames(modelIds);
        Map<Long, ModelAvailability> availability = modelCatalog.checkAvailability(modelIds);
        String deletedModelName = deletedModelName();
        List<AgentModelVO> models = new ArrayList<>(modelRows.size());
        Long defaultModelId = null;
        String defaultModelName = "";
        String defaultModelChannelName = "";
        for (AiAgentModel row : modelRows) {
            boolean isDefault = row.getIsDefault() != null && row.getIsDefault().isYes();
            String modelName = modelNames.getOrDefault(row.getModelId(), deletedModelName);
            String channelName = modelChannelNames.getOrDefault(row.getModelId(), "");
            ModelAvailability item = availability.get(row.getModelId());
            int modelStatus = item != null && item.modelEnabled()
                    ? EnabledStatus.ENABLED.code() : EnabledStatus.DISABLED.code();
            models.add(new AgentModelVO(row.getModelId(), modelName, channelName, isDefault, modelStatus));
            if (isDefault) {
                defaultModelId = row.getModelId();
                defaultModelName = modelName;
                defaultModelChannelName = channelName;
            }
        }
        List<AgentSkillVO> skills = agentSkillMapper.selectActiveByAgentId(id).stream()
                .map(row -> new AgentSkillVO(row.getSkillId(), row.getSkillName()))
                .toList();
        List<String> toolKeys = agentToolMapper.selectActiveByAgentId(id).stream()
                .map(AiAgentTool::getToolKey)
                .toList();
        List<String> questions = questionsCodec.decode(agent.getSuggestedQuestions());
        boolean bound = bindingMapper.existsActiveByAgentId(id);
        AgentCompactionConfig compactionConfig = compactionConfigCodec.decode(agent.getCompactionConfig());
        return converter.toDetailVO(agent, defaultModelId, defaultModelName, defaultModelChannelName, models,
                skills, toolKeys, questions, bound, compactionConfig);
    }

    /**
     * 新建智能体：一次写入基本信息与模型、技能、工具挂载关系。
     *
     * @param request 新建入参
     * @return 新建后的详情
     * @throws BusinessException 名称非法 / 已存在 / 模型或技能不可用 / 工具不合法
     */
    @Transactional
    public AgentDetailVO create(AgentCreateRequest request) {
        String name = normalizeName(request.name());
        assertNameAvailable(name, null);
        String systemPrompt = normalizePrompt(request.systemPrompt());
        String description = normalizeText(request.description(), MAX_DESCRIPTION_LENGTH, "description");
        String icon = normalizeText(request.icon(), MAX_ICON_LENGTH, "icon");
        String welcome = normalizeText(request.welcomeMessage(), MAX_WELCOME_LENGTH, "welcomeMessage");
        String questions = questionsCodec.normalize(request.suggestedQuestions());
        int sort = normalizeSort(request.sort());
        List<Long> modelIds = validateModels(request.modelIds(), request.defaultModelId());
        Map<Long, SkillAvailability> skills = validateSkills(request.skillIds());
        List<String> toolKeys = validateTools(request.toolKeys());

        AiAgent agent = new AiAgent();
        agent.setName(name);
        agent.setDescription(description);
        agent.setIcon(icon);
        agent.setSystemPrompt(systemPrompt);
        agent.setWelcomeMessage(welcome);
        agent.setSuggestedQuestions(questions);
        agent.setStatus(EnabledStatus.ENABLED);
        agent.setSort(sort);
        try {
            agentMapper.insert(agent);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ErrorCode.AGENT_NAME_EXISTS, e);
        }
        insertModels(agent.getId(), modelIds, request.defaultModelId());
        insertSkills(agent.getId(), skills);
        insertTools(agent.getId(), toolKeys);
        log.info("Agent created agentId={} models={} skills={} tools={}", agent.getId(), modelIds.size(),
                skills.size(), toolKeys.size());
        return detail(agent.getId());
    }

    /**
     * 保存基本信息。
     *
     * @param id      智能体 ID
     * @param request 基本信息入参
     * @return 更新后的详情
     * @throws BusinessException 智能体不存在 / 名称非法或已存在
     */
    @Transactional
    public AgentDetailVO updateBasic(Long id, AgentBasicUpdateRequest request) {
        lockAgent(id);
        String name = normalizeName(request.name());
        assertNameAvailable(name, id);
        AiAgent patch = new AiAgent();
        patch.setId(id);
        patch.setName(name);
        patch.setDescription(normalizeText(request.description(), MAX_DESCRIPTION_LENGTH, "description"));
        patch.setIcon(normalizeText(request.icon(), MAX_ICON_LENGTH, "icon"));
        patch.setSort(normalizeSort(request.sort()));
        try {
            if (agentMapper.updateById(patch) == 0) {
                throw new BusinessException(ErrorCode.AGENT_NOT_FOUND, id);
            }
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ErrorCode.AGENT_NAME_EXISTS, e);
        }
        log.info("Agent basic updated agentId={}", id);
        return detail(id);
    }

    /**
     * 保存提示词、欢迎语与推荐问题。
     *
     * @param id      智能体 ID
     * @param request 提示词入参
     * @return 更新后的详情
     * @throws BusinessException 智能体不存在 / 提示词或推荐问题不合法
     */
    @Transactional
    public AgentDetailVO updatePrompt(Long id, AgentPromptUpdateRequest request) {
        lockAgent(id);
        AiAgent patch = new AiAgent();
        patch.setId(id);
        patch.setSystemPrompt(normalizePrompt(request.systemPrompt()));
        patch.setWelcomeMessage(normalizeText(request.welcomeMessage(), MAX_WELCOME_LENGTH, "welcomeMessage"));
        patch.setSuggestedQuestions(questionsCodec.normalize(request.suggestedQuestions()));
        if (agentMapper.updateById(patch) == 0) {
            throw new BusinessException(ErrorCode.AGENT_NOT_FOUND, id);
        }
        log.info("Agent prompt updated agentId={}", id);
        return detail(id);
    }

    /**
     * 整体替换模型集合与默认模型。
     *
     * @param id      智能体 ID
     * @param request 模型入参
     * @return 更新后的详情
     * @throws BusinessException 智能体不存在 / 模型不可用 / 默认模型不合法
     */
    @Transactional
    public AgentDetailVO updateModels(Long id, AgentModelsUpdateRequest request) {
        AiAgent agent = lockAgent(id);
        List<Long> modelIds = validateModels(request.modelIds(), request.defaultModelId());
        AgentCompactionConfig compactionConfig = compactionConfigCodec.decode(agent.getCompactionConfig());
        if (compactionConfig.triggerType() == CompactionTriggerType.CONTEXT_PERCENT) {
            assertContextWindowAvailable(request.defaultModelId());
        }
        agentModelMapper.logicalDeleteByAgentId(id);
        insertModels(id, modelIds, request.defaultModelId());
        log.info("Agent models updated agentId={} models={}", id, modelIds.size());
        return detail(id);
    }

    /**
     * 保存智能体上下文压缩配置。
     *
     * @param id      智能体 ID
     * @param request 压缩配置入参
     * @return 更新后的详情
     * @throws BusinessException 智能体不存在 / 压缩配置非法 / 默认模型无有效最大上下文
     */
    @Transactional
    public AgentDetailVO updateCompaction(Long id, AgentCompactionUpdateRequest request) {
        lockAgent(id);
        AgentCompactionConfig config = compactionConfigCodec.validate(request);
        AiAgentModel defaultModel = requireAvailableDefaultModel(id);
        if (config.triggerType() == CompactionTriggerType.CONTEXT_PERCENT) {
            assertContextWindowAvailable(defaultModel.getModelId());
        }
        AiAgent patch = new AiAgent();
        patch.setId(id);
        patch.setCompactionConfig(compactionConfigCodec.encode(config));
        if (agentMapper.updateById(patch) == 0) {
            throw new BusinessException(ErrorCode.AGENT_NOT_FOUND, id);
        }
        log.info("Agent compaction updated agentId={} triggerType={} mode={}", id,
                config.triggerType(), config.compactionMode());
        return detail(id);
    }

    private AiAgentModel requireAvailableDefaultModel(Long agentId) {
        AiAgentModel defaultModel = agentModelMapper.selectDefaultByAgentId(agentId);
        if (defaultModel == null) {
            throw new BusinessException(ErrorCode.AGENT_MODEL_UNAVAILABLE, agentId);
        }
        ModelAvailability availability = modelCatalog.checkAvailable(defaultModel.getModelId());
        if (availability == null) {
            throw new BusinessException(ErrorCode.AI_MODEL_NOT_FOUND, defaultModel.getModelId());
        }
        if (!availability.available()) {
            throw new BusinessException(ErrorCode.AGENT_MODEL_UNAVAILABLE, defaultModel.getModelId());
        }
        return defaultModel;
    }

    private void assertContextWindowAvailable(Long modelId) {
        Integer contextWindowTokens = modelCatalog.findContextWindowTokens(modelId);
        if (contextWindowTokens == null || contextWindowTokens <= 0) {
            throw new BusinessException(ErrorCode.AGENT_COMPACTION_CONTEXT_REQUIRED);
        }
    }

    /**
     * 整体替换技能与工具挂载。
     *
     * @param id      智能体 ID
     * @param request 能力入参
     * @return 更新后的详情
     * @throws BusinessException 智能体不存在 / 技能或工具不合法
     */
    @Transactional
    public AgentDetailVO updateCapabilities(Long id, AgentCapabilitiesUpdateRequest request) {
        lockAgent(id);
        Map<Long, SkillAvailability> skills = validateSkills(request.skillIds());
        List<String> toolKeys = validateTools(request.toolKeys());
        agentSkillMapper.logicalDeleteByAgentId(id);
        agentToolMapper.logicalDeleteByAgentId(id);
        insertSkills(id, skills);
        insertTools(id, toolKeys);
        log.info("Agent capabilities updated agentId={} skills={} tools={}", id, skills.size(), toolKeys.size());
        return detail(id);
    }

    /**
     * 启用 / 停用智能体；被任一渠道账号绑定时不允许停用。
     *
     * @param id     智能体 ID
     * @param status 目标状态：0 停用 / 1 启用
     * @throws BusinessException 状态非法 / 智能体不存在 / 被渠道绑定
     */
    @Transactional
    public void changeStatus(Long id, Integer status) {
        EnabledStatus target = EnabledStatus.ofCodeOrThrow(status, "status");
        if (target == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "status");
        }
        lockAgent(id);
        if (!target.isEnabled() && bindingMapper.countActiveByAgentId(id) > 0) {
            log.info("Agent disable rejected, bound to channel agentId={}", id);
            throw new BusinessException(ErrorCode.AGENT_CHANNEL_BOUND_PROTECTED);
        }
        AiAgent patch = new AiAgent();
        patch.setId(id);
        patch.setStatus(target);
        if (agentMapper.updateById(patch) == 0) {
            throw new BusinessException(ErrorCode.AGENT_NOT_FOUND, id);
        }
        log.info("Agent status updated agentId={} status={}", id, target.code());
    }

    /**
     * 逻辑删除智能体与挂载关系；被任一渠道账号绑定时不允许删除。
     *
     * @param id 智能体 ID
     * @throws BusinessException 智能体不存在 / 被渠道绑定
     */
    @Transactional
    public void delete(Long id) {
        lockAgent(id);
        if (bindingMapper.countActiveByAgentId(id) > 0) {
            log.info("Agent delete rejected, bound to channel agentId={}", id);
            throw new BusinessException(ErrorCode.AGENT_CHANNEL_BOUND_PROTECTED);
        }
        if (agentMapper.deleteById(id) == 0) {
            throw new BusinessException(ErrorCode.AGENT_NOT_FOUND, id);
        }
        agentModelMapper.logicalDeleteByAgentId(id);
        agentSkillMapper.logicalDeleteByAgentId(id);
        agentToolMapper.logicalDeleteByAgentId(id);
        log.info("Agent deleted agentId={}", id);
    }

    private AiAgent lockAgent(Long id) {
        if (id == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "id");
        }
        agentMapper.lockById(id);
        AiAgent agent = agentMapper.selectActiveById(id);
        if (agent == null) {
            throw new BusinessException(ErrorCode.AGENT_NOT_FOUND, id);
        }
        return agent;
    }

    private AiAgent requireAgent(Long id) {
        AiAgent agent = id == null ? null : agentMapper.selectActiveById(id);
        if (agent == null) {
            throw new BusinessException(ErrorCode.AGENT_NOT_FOUND, id);
        }
        return agent;
    }

    private String normalizeName(String name) {
        String value = name == null ? "" : name.trim();
        if (value.isEmpty() || value.length() > MAX_NAME_LENGTH) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "name");
        }
        return value;
    }

    private void assertNameAvailable(String name, Long excludeId) {
        if (agentMapper.existsByName(name, excludeId)) {
            throw new BusinessException(ErrorCode.AGENT_NAME_EXISTS);
        }
    }

    private String normalizePrompt(String prompt) {
        String value = prompt == null ? "" : prompt;
        if (value.isBlank()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "systemPrompt");
        }
        if (value.getBytes(StandardCharsets.UTF_8).length > MAX_PROMPT_BYTES) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "systemPrompt");
        }
        return value;
    }

    private String normalizeText(String value, int maxLength, String field) {
        String text = value == null ? "" : value.trim();
        if (text.length() > maxLength) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, field);
        }
        return text;
    }

    private String deletedModelName() {
        return messageHelper.get(MessageKeys.AGENT_MODEL_DELETED);
    }

    private int normalizeSort(Integer sort) {
        int value = sort == null ? 0 : sort;
        if (value < 0 || value > MAX_SORT) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "sort");
        }
        return value;
    }

    private List<Long> validateModels(List<Long> modelIds, Long defaultModelId) {
        if (modelIds == null) {
            throw new BusinessException(ErrorCode.AGENT_MODEL_REQUIRED);
        }
        List<Long> ordered = dedupeIds(modelIds, "modelIds");
        if (ordered.isEmpty()) {
            throw new BusinessException(ErrorCode.AGENT_MODEL_REQUIRED);
        }
        if (defaultModelId == null || !ordered.contains(defaultModelId)) {
            throw new BusinessException(ErrorCode.AGENT_DEFAULT_MODEL_INVALID);
        }
        ordered.stream().sorted().forEach(modelCatalog::lockForReference);
        Map<Long, ModelAvailability> availability = modelCatalog.checkAvailability(ordered);
        for (Long modelId : ordered) {
            ModelAvailability item = availability.get(modelId);
            if (item == null) {
                throw new BusinessException(ErrorCode.AI_MODEL_NOT_FOUND, modelId);
            }
            if (!item.available()) {
                throw new BusinessException(ErrorCode.AGENT_MODEL_UNAVAILABLE, modelId);
            }
        }
        return ordered;
    }

    private Map<Long, SkillAvailability> validateSkills(List<Long> skillIds) {
        if (skillIds == null || skillIds.isEmpty()) {
            return Map.of();
        }
        List<Long> ordered = dedupeIds(skillIds, "skillIds");
        skillAvailabilityChecker.lockForReference(ordered);
        Map<Long, SkillAvailability> availability = skillAvailabilityChecker.checkByIds(ordered);
        Map<Long, SkillAvailability> result = new LinkedHashMap<>();
        for (Long skillId : ordered) {
            SkillAvailability item = availability.get(skillId);
            if (item == null || !item.available()) {
                throw new BusinessException(ErrorCode.AGENT_SKILL_NOT_AVAILABLE,
                        item == null ? skillId : item.name());
            }
            result.put(skillId, item);
        }
        return result;
    }

    private List<String> validateTools(List<String> toolKeys) {
        return toolRegistry.validateSelection(toolKeys);
    }

    private static List<Long> dedupeIds(List<Long> ids, String field) {
        LinkedHashSet<Long> distinct = new LinkedHashSet<>();
        for (Long id : ids) {
            if (id == null) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, field);
            }
            distinct.add(id);
        }
        return List.copyOf(distinct);
    }

    private void insertModels(Long agentId, List<Long> modelIds, Long defaultModelId) {
        int sort = 0;
        for (Long modelId : modelIds) {
            AiAgentModel row = new AiAgentModel();
            row.setAgentId(agentId);
            row.setModelId(modelId);
            row.setIsDefault(modelId.equals(defaultModelId) ? YesNo.YES : YesNo.NO);
            row.setSort(sort++);
            agentModelMapper.insert(row);
        }
    }

    private void insertSkills(Long agentId, Map<Long, SkillAvailability> skills) {
        skills.forEach((skillId, availability) -> {
            AiAgentSkill row = new AiAgentSkill();
            row.setAgentId(agentId);
            row.setSkillId(skillId);
            row.setSkillName(availability.name());
            agentSkillMapper.insert(row);
        });
    }

    private void insertTools(Long agentId, List<String> toolKeys) {
        for (String toolKey : toolKeys) {
            AiAgentTool row = new AiAgentTool();
            row.setAgentId(agentId);
            row.setToolKey(toolKey);
            agentToolMapper.insert(row);
        }
    }
}
