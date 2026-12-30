package com.dayixia.ai.modelconfig.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.dayixia.ai.modelconfig.api.ModelCatalog;
import com.dayixia.ai.modelconfig.api.enums.Modality;
import com.dayixia.ai.modelconfig.api.model.ModelAvailability;
import com.dayixia.ai.modelconfig.api.model.ModelCallConfig;
import com.dayixia.ai.modelconfig.crypto.ApiKeyCipher;
import com.dayixia.ai.modelconfig.entity.AiChannel;
import com.dayixia.ai.modelconfig.entity.AiModel;
import com.dayixia.ai.modelconfig.mapper.AiChannelMapper;
import com.dayixia.ai.modelconfig.mapper.AiModelMapper;
import com.dayixia.ai.support.ExtParamsCodec;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 模型运行契约实现：读取模型与所属通道状态，并在运行时调用配置查询时解密密钥。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ModelCatalogService implements ModelCatalog {

    private static final Duration DEFAULT_REQUEST_TIMEOUT = Duration.ofSeconds(120);

    private final AiModelMapper modelMapper;
    private final AiChannelMapper channelMapper;
    private final ApiKeyCipher apiKeyCipher;
    private final ExtParamsCodec extParamsCodec;

    @Override
    public ModelAvailability checkAvailable(Long modelId) {
        if (modelId == null) {
            return null;
        }
        AiModel model = modelMapper.selectById(modelId);
        if (model == null) {
            return null;
        }
        AiChannel channel = channelMapper.selectById(model.getChannelId());
        if (channel == null) {
            return null;
        }
        return new ModelAvailability(model.getId(), model.getDisplayName(), model.isEnabled(),
                channel.isEnabled(), Modality.containsText(model.getOutputModalities()));
    }

    @Override
    public Map<Long, ModelAvailability> checkAvailability(Collection<Long> modelIds) {
        if (modelIds == null || modelIds.isEmpty()) {
            return Map.of();
        }
        Set<Long> distinct = modelIds.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        if (distinct.isEmpty()) {
            return Map.of();
        }
        List<AiModel> models = modelMapper.selectAvailabilityByIds(distinct);
        if (models.isEmpty()) {
            return Map.of();
        }
        Set<Long> channelIds = models.stream()
                .map(AiModel::getChannelId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, Boolean> channelEnabled = new HashMap<>();
        for (AiChannel channel : channelMapper.selectStatusByIds(channelIds)) {
            channelEnabled.put(channel.getId(), channel.isEnabled());
        }
        Map<Long, ModelAvailability> result = new HashMap<>();
        for (AiModel model : models) {
            Boolean enabled = channelEnabled.get(model.getChannelId());
            if (enabled == null) {
                continue;
            }
            result.put(model.getId(), new ModelAvailability(model.getId(), model.getDisplayName(),
                    model.isEnabled(), enabled, Modality.containsText(model.getOutputModalities())));
        }
        return result;
    }

    @Override
    public Map<Long, String> findDisplayNames(Collection<Long> modelIds) {
        return modelMapper.selectNamesByIds(modelIds);
    }

    @Override
    public Map<Long, String> findChannelNames(Collection<Long> modelIds) {
        if (modelIds == null || modelIds.isEmpty()) {
            return Map.of();
        }
        Set<Long> distinct = modelIds.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        if (distinct.isEmpty()) {
            return Map.of();
        }
        List<AiModel> models = modelMapper.selectList(
                new LambdaQueryWrapper<AiModel>()
                        .select(AiModel::getId, AiModel::getChannelId)
                        .in(AiModel::getId, distinct));
        Set<Long> channelIds = models.stream()
                .map(AiModel::getChannelId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> channelNames = new HashMap<>();
        for (AiChannel channel : channelMapper.selectNamesByIds(channelIds)) {
            channelNames.put(channel.getId(), channel.getName());
        }
        Map<Long, String> result = new HashMap<>();
        for (AiModel model : models) {
            result.put(model.getId(), channelNames.getOrDefault(model.getChannelId(), ""));
        }
        return result;
    }

    @Override
    public ModelCallConfig findCallConfig(Long modelId) {
        if (modelId == null) {
            return null;
        }
        AiModel model = modelMapper.selectById(modelId);
        if (model == null || !model.isEnabled()) {
            log.warn("Model call config unavailable modelId={} reason=model-missing-or-disabled", modelId);
            return null;
        }
        AiChannel channel = channelMapper.selectById(model.getChannelId());
        if (channel == null || !channel.isEnabled()) {
            log.warn("Model call config unavailable modelId={} reason=channel-missing-or-disabled", modelId);
            return null;
        }

        if (channel.getProtocol() == null || StringUtils.isBlank(channel.getBaseUrl())
                || StringUtils.isBlank(channel.getApiKeyCipher()) || StringUtils.isBlank(model.getModelKey())) {
            log.warn("Model call config incomplete modelId={}", modelId);
            return null;
        }
        String apiKey;
        try {
            apiKey = apiKeyCipher.decrypt(channel.getApiKeyCipher());
        } catch (IllegalStateException e) {
            log.error("Failed to decrypt api key for model call modelId={} channelId={}",
                    modelId, channel.getId(), e);
            return null;
        }
        return new ModelCallConfig(
                channel.getProtocol(),
                channel.getBaseUrl(),
                model.getModelKey(),
                apiKey,
                model.getTemperature(),
                model.getMaxTokens(),
                extParamsCodec.decode(model.getExtParams()),
                DEFAULT_REQUEST_TIMEOUT,
                model.getContextWindowTokens() == null ? 262144 : model.getContextWindowTokens());
    }

    @Override
    public Integer findContextWindowTokens(Long modelId) {
        if (modelId == null) {
            return null;
        }
        AiModel model = modelMapper.selectById(modelId);
        return model == null ? null : model.getContextWindowTokens();
    }

    @Override
    public void lockForReference(Long modelId) {
        if (modelId != null) {
            modelMapper.lockById(modelId);
        }
    }
}
