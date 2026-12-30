package com.dayixia.ai.modelconfig.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.dayixia.ai.modelconfig.api.ModelReferenceChecker;
import com.dayixia.ai.modelconfig.api.enums.Modality;
import com.dayixia.ai.modelconfig.api.model.*;
import com.dayixia.ai.modelconfig.converter.AiModelConverter;
import com.dayixia.ai.modelconfig.entity.AiChannel;
import com.dayixia.ai.modelconfig.entity.AiModel;
import com.dayixia.ai.modelconfig.mapper.AiChannelMapper;
import com.dayixia.ai.modelconfig.mapper.AiModelMapper;
import com.dayixia.ai.support.ExtParamsCodec;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.PageParams;
import com.dayixia.common.PageResult;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.common.enums.YesNo;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 模型管理（具体类，不建接口）。
 *
 * <p>负责模态规范化、扩展参数校验、模型标识唯一性、默认模型保护与默认切换；
 * 默认切换在单个事务内先清旧后置新，保证全平台至多一个默认模型。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiModelService {

    private static final int DEFAULT_SORT = 0;
    private static final int DEFAULT_MAX_TOKENS = 0;
    private static final int DEFAULT_CONTEXT_WINDOW_TOKENS = 262144;
    private static final int MAX_CONTEXT_WINDOW_TOKENS = 10_000_000;
    private static final BigDecimal DEFAULT_TEMPERATURE = new BigDecimal("1.00");

    private final AiModelMapper modelMapper;
    private final AiChannelMapper channelMapper;
    private final AiModelConverter modelConverter;
    private final ExtParamsCodec extParamsCodec;
    private final ModelConnectivityTester connectivityTester;
    private final ModelReferenceChecker modelReferenceChecker;

    /**
     * 分页查询模型，支持通道、关键字与状态筛选；出参带所属通道名。
     *
     * @param query 查询条件（分页口径见 {@link PageParams#normalize(Integer, Integer)}）
     * @return 分页结果
     */
    @Transactional(readOnly = true)
    public PageResult<ModelVO> pageModels(ModelPageQuery query) {
        PageParams params = PageParams.normalize(query.page(), query.size());
        IPage<AiModel> result = modelMapper.selectPageByCondition(new Page<>(params.page(), params.size()),
                query.channelId(), query.keyword(), EnabledStatus.ofCodeOrThrow(query.status(), "status"),
                query.outputModality());
        Map<Long, String> channelNames = loadChannelNames(result.getRecords());
        List<ModelVO> list = result.getRecords().stream()
                .map(model -> modelConverter.toVO(model, channelNames.getOrDefault(model.getChannelId(), "")))
                .toList();
        return new PageResult<>(result.getTotal(), params.page(), params.size(), list);
    }

    /**
     * 新增模型：校验通道存在与标识唯一，规范化模态，非文本输出统一落默认参数。
     *
     * @param request 新增入参
     * @return 新建模型出参
     * @throws BusinessException 通道不存在 / 模型标识已存在 / 扩展参数不合法
     */
    @Transactional
    public ModelVO createModel(ModelCreateRequest request) {
        AiChannel channel = requireChannel(request.channelId());
        if (modelMapper.existsByChannelIdAndModelKey(request.channelId(), request.modelKey(), null)) {
            throw new BusinessException(ErrorCode.AI_MODEL_KEY_EXISTS);
        }
        String outputModalities = Modality.toStorage(request.outputModalities());
        AiModel model = new AiModel();
        model.setChannelId(request.channelId());
        model.setModelKey(request.modelKey());
        model.setDisplayName(request.displayName());
        model.setInputModalities(Modality.toStorage(request.inputModalities()));
        model.setOutputModalities(outputModalities);
        model.setTemperature(resolveTemperature(outputModalities, request.temperature()));
        model.setMaxTokens(resolveMaxTokens(outputModalities, request.maxTokens()));
        model.setContextWindowTokens(resolveContextWindowTokens(request.contextWindowTokens(), true));
        model.setExtParams(extParamsCodec.normalizeForModel(request.extParams()));
        model.setIsDefault(YesNo.NO);
        model.setStatus(EnabledStatus.ENABLED);
        model.setSort(request.sort() == null ? DEFAULT_SORT : request.sort());
        try {
            modelMapper.insert(model);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ErrorCode.AI_MODEL_KEY_EXISTS, e);
        }
        log.info("AI model created modelId={} channelId={}", model.getId(), model.getChannelId());
        return modelConverter.toVO(model, channel.getName());
    }

    /**
     * 编辑模型：所属通道不可变更；默认模型不能改为非文本输出。
     *
     * @param id      模型 ID
     * @param request 编辑入参
     * @return 更新后的模型出参
     * @throws BusinessException 模型不存在 / 标识已存在 / 默认模型改为非文本输出 / 扩展参数不合法
     */
    @Transactional
    public ModelVO updateModel(Long id, ModelUpdateRequest request) {
        AiModel existing = modelMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(ErrorCode.AI_MODEL_NOT_FOUND, id);
        }
        if (!existing.getModelKey().equals(request.modelKey())
                && modelMapper.existsByChannelIdAndModelKey(existing.getChannelId(), request.modelKey(), id)) {
            throw new BusinessException(ErrorCode.AI_MODEL_KEY_EXISTS);
        }
        String outputModalities = Modality.toStorage(request.outputModalities());
        if (existing.isDefaultModel() && !Modality.containsText(outputModalities)) {
            throw new BusinessException(ErrorCode.AI_MODEL_OUTPUT_TEXT_REQUIRED);
        }
        AiModel patch = new AiModel();
        patch.setId(id);
        patch.setModelKey(request.modelKey());
        patch.setDisplayName(request.displayName());
        patch.setInputModalities(Modality.toStorage(request.inputModalities()));
        patch.setOutputModalities(outputModalities);
        patch.setTemperature(resolveTemperature(outputModalities, request.temperature()));
        patch.setMaxTokens(resolveMaxTokens(outputModalities, request.maxTokens()));
        if (request.contextWindowTokens() != null) {
            patch.setContextWindowTokens(resolveContextWindowTokens(request.contextWindowTokens(), false));
        }
        patch.setSort(request.sort() == null ? DEFAULT_SORT : request.sort());
        if (request.extParams() != null) {
            patch.setExtParams(extParamsCodec.normalizeForModel(request.extParams()));
        }
        try {
            if (modelMapper.updateById(patch) == 0) {
                throw new BusinessException(ErrorCode.AI_MODEL_NOT_FOUND, id);
            }
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ErrorCode.AI_MODEL_KEY_EXISTS, e);
        }
        AiModel latest = modelMapper.selectById(id);
        if (latest == null) {
            throw new BusinessException(ErrorCode.AI_MODEL_NOT_FOUND, id);
        }
        log.info("AI model updated modelId={}", id);
        return modelConverter.toVO(latest, channelNameOf(latest.getChannelId()));
    }

    /**
     * 启用 / 停用模型；默认模型不允许停用，被智能体引用时不允许停用。
     *
     * @param id     模型 ID
     * @param status 目标状态：0 停用 / 1 启用
     * @throws BusinessException 状态非法 / 模型不存在 / 默认模型不可停用 / 模型已被智能体引用
     */
    @Transactional
    public void changeStatus(Long id, Integer status) {
        EnabledStatus target = EnabledStatus.ofCodeOrThrow(status, "status");
        if (target == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "status");
        }
        modelMapper.lockById(id);
        AiModel model = modelMapper.selectById(id);
        if (model == null) {
            throw new BusinessException(ErrorCode.AI_MODEL_NOT_FOUND, id);
        }
        if (!target.isEnabled() && model.isDefaultModel()) {
            throw new BusinessException(ErrorCode.AI_DEFAULT_MODEL_PROTECTED);
        }
        if (!target.isEnabled() && modelReferenceChecker.countByModelId(id) > 0) {
            log.info("AI model disable rejected, referenced by agent modelId={}", id);
            throw new BusinessException(ErrorCode.AI_MODEL_IN_USE_BY_AGENT);
        }
        AiModel patch = new AiModel();
        patch.setId(id);
        patch.setStatus(target);
        if (modelMapper.updateById(patch) == 0) {
            throw new BusinessException(ErrorCode.AI_MODEL_NOT_FOUND, id);
        }
        log.info("AI model status updated modelId={} status={}", id, target.code());
    }

    /**
     * 设为平台默认模型：要求模型与通道均启用、输出含文本；已是默认时幂等返回。
     *
     * @param id 模型 ID
     * @throws BusinessException 模型不存在 / 模型或通道未启用 / 输出不含文本
     */
    @Transactional
    public void setDefault(Long id) {
        AiModel model = modelMapper.selectById(id);
        if (model == null) {
            throw new BusinessException(ErrorCode.AI_MODEL_NOT_FOUND, id);
        }
        AiChannel channel = channelMapper.selectById(model.getChannelId());
        if (channel == null) {
            throw new BusinessException(ErrorCode.AI_CHANNEL_NOT_FOUND, model.getChannelId());
        }
        if (!model.isEnabled() || !channel.isEnabled()) {
            throw new BusinessException(ErrorCode.AI_MODEL_NOT_AVAILABLE);
        }
        if (!Modality.containsText(model.getOutputModalities())) {
            throw new BusinessException(ErrorCode.AI_MODEL_OUTPUT_TEXT_REQUIRED);
        }
        if (model.isDefaultModel()) {
            return;
        }
        modelMapper.clearDefault(id);
        AiModel patch = new AiModel();
        patch.setId(id);
        patch.setIsDefault(YesNo.YES);
        if (modelMapper.updateById(patch) == 0) {
            throw new BusinessException(ErrorCode.AI_MODEL_NOT_FOUND, id);
        }
        log.info("Default AI model changed modelId={} channelId={}", id, model.getChannelId());
    }

    /**
     * 逻辑删除模型；默认模型不允许删除，被智能体引用时不允许删除；模型标识不释放。
     *
     * @param id 模型 ID
     * @throws BusinessException 模型不存在 / 默认模型不可删除 / 模型已被智能体引用
     */
    @Transactional
    public void deleteModel(Long id) {
        modelMapper.lockById(id);
        AiModel model = modelMapper.selectById(id);
        if (model == null) {
            throw new BusinessException(ErrorCode.AI_MODEL_NOT_FOUND, id);
        }
        if (model.isDefaultModel()) {
            throw new BusinessException(ErrorCode.AI_DEFAULT_MODEL_PROTECTED);
        }
        if (modelReferenceChecker.countByModelId(id) > 0) {
            log.info("AI model delete rejected, referenced by agent modelId={}", id);
            throw new BusinessException(ErrorCode.AI_MODEL_IN_USE_BY_AGENT);
        }
        if (modelMapper.deleteById(id) == 0) {
            throw new BusinessException(ErrorCode.AI_MODEL_NOT_FOUND, id);
        }
        log.info("AI model deleted modelId={} channelId={}", id, model.getChannelId());
    }

    /**
     * 对模型发起一次连通性测试，结果不落库、不改变模型状态。
     *
     * @param id 模型 ID
     * @return 测试结果
     * @throws BusinessException 模型或通道不存在 / 模型不支持测试 / 密钥解密失败
     */
    public ModelTestResultVO testModel(Long id) {
        AiModel model = modelMapper.selectById(id);
        if (model == null) {
            throw new BusinessException(ErrorCode.AI_MODEL_NOT_FOUND, id);
        }
        AiChannel channel = channelMapper.selectById(model.getChannelId());
        if (channel == null) {
            throw new BusinessException(ErrorCode.AI_CHANNEL_NOT_FOUND, model.getChannelId());
        }
        return connectivityTester.test(model, channel);
    }

    private AiChannel requireChannel(Long channelId) {
        AiChannel channel = channelMapper.selectById(channelId);
        if (channel == null) {
            throw new BusinessException(ErrorCode.AI_CHANNEL_NOT_FOUND, channelId);
        }
        return channel;
    }

    private String channelNameOf(Long channelId) {
        AiChannel channel = channelMapper.selectById(channelId);
        return channel == null ? "" : channel.getName();
    }

    private Map<Long, String> loadChannelNames(List<AiModel> models) {
        Set<Long> channelIds = models.stream()
                .map(AiModel::getChannelId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (channelIds.isEmpty()) {
            return Map.of();
        }
        return channelMapper.selectNamesByIds(channelIds).stream()
                .collect(Collectors.toMap(AiChannel::getId, AiChannel::getName));
    }

    private BigDecimal resolveTemperature(String outputModalities, BigDecimal requested) {
        if (!Modality.containsText(outputModalities) || requested == null) {
            return DEFAULT_TEMPERATURE;
        }
        return requested.setScale(2, RoundingMode.HALF_UP);
    }

    private int resolveMaxTokens(String outputModalities, Integer requested) {
        if (!Modality.containsText(outputModalities) || requested == null) {
            return DEFAULT_MAX_TOKENS;
        }
        return requested;
    }

    private int resolveContextWindowTokens(Integer requested, boolean useDefaultWhenMissing) {
        if (requested == null) {
            if (useDefaultWhenMissing) {
                return DEFAULT_CONTEXT_WINDOW_TOKENS;
            }
            throw new BusinessException(ErrorCode.PARAM_INVALID, "contextWindowTokens");
        }
        if (requested <= 0 || requested > MAX_CONTEXT_WINDOW_TOKENS) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "contextWindowTokens");
        }
        return requested;
    }
}
