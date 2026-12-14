package com.dayixia.ai.modelconfig.service;

import com.dayixia.ai.modelconfig.api.ModelReferenceChecker;
import com.dayixia.ai.modelconfig.api.model.ChannelCreateRequest;
import com.dayixia.ai.modelconfig.api.model.ChannelUpdateRequest;
import com.dayixia.ai.modelconfig.api.model.ChannelVO;
import com.dayixia.ai.modelconfig.converter.AiChannelConverter;
import com.dayixia.ai.modelconfig.crypto.ApiKeyCipher;
import com.dayixia.ai.modelconfig.entity.AiChannel;
import com.dayixia.ai.modelconfig.mapper.AiChannelMapper;
import com.dayixia.ai.modelconfig.mapper.AiModelMapper;
import com.dayixia.ai.support.ExtParamsCodec;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 接入通道管理（具体类，不建接口）。
 *
 * <p>负责密钥加密与脱敏、扩展参数校验、名称唯一性与删除 / 停用保护；
 * 任何日志都不记录密钥与扩展参数原文。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiChannelService {

    private static final int DEFAULT_SORT = 0;

    private final AiChannelMapper channelMapper;
    private final AiModelMapper modelMapper;
    private final AiChannelConverter channelConverter;
    private final ApiKeyCipher apiKeyCipher;
    private final ExtParamsCodec extParamsCodec;
    private final ModelReferenceChecker modelReferenceChecker;

    /**
     * 查询全部通道，按品牌、排序值、ID 升序，含模型数量与脱敏密钥。
     *
     * @return 通道出参列表
     * @throws BusinessException 密钥脱敏失败（按系统异常处理）
     */
    @Transactional(readOnly = true)
    public List<ChannelVO> listChannels() {
        List<AiChannel> channels = channelMapper.selectAllOrdered();
        List<Long> channelIds = channels.stream().map(AiChannel::getId).toList();
        Map<Long, Integer> modelCounts = modelMapper.countByChannelIds(channelIds);
        List<ChannelVO> result = new ArrayList<>(channels.size());
        for (AiChannel channel : channels) {
            String apiKeyMasked = maskApiKey(channel);
            int modelCount = modelCounts.getOrDefault(channel.getId(), 0);
            result.add(channelConverter.toVO(channel, apiKeyMasked, channel.isApiKeyConfigured(), modelCount));
        }
        return result;
    }

    /**
     * 新增通道：名称唯一校验、Base URL 归一化、密钥加密后落库，状态置为启用。
     *
     * @param request 新增入参
     * @return 新建通道出参（密钥脱敏）
     * @throws BusinessException 名称已存在 / 扩展参数不合法
     */
    @Transactional
    public ChannelVO createChannel(ChannelCreateRequest request) {
        String baseUrl = normalizeBaseUrl(request.baseUrl());
        if (channelMapper.selectByName(request.name()) != null) {
            throw new BusinessException(ErrorCode.AI_CHANNEL_NAME_EXISTS);
        }
        String extParams = extParamsCodec.normalizeForChannel(request.extParams());
        AiChannel channel = new AiChannel();
        channel.setBrand(request.brand());
        channel.setName(request.name());
        channel.setProtocol(request.protocol());
        channel.setBaseUrl(baseUrl);
        channel.setApiKeyCipher(apiKeyCipher.encrypt(request.apiKey()));
        channel.setExtParams(extParams);
        channel.setStatus(EnabledStatus.ENABLED);
        channel.setSort(request.sort() == null ? DEFAULT_SORT : request.sort());
        try {
            channelMapper.insert(channel);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ErrorCode.AI_CHANNEL_NAME_EXISTS, e);
        }
        log.info("AI channel created channelId={}", channel.getId());
        return channelConverter.toVO(channel, maskApiKey(channel), channel.isApiKeyConfigured(), 0);
    }

    /**
     * 编辑通道：密钥留空保持原密文；扩展参数 null 保持不变、空对象清空、对象整体替换。
     *
     * @param id      通道 ID
     * @param request 编辑入参
     * @return 更新后的通道出参
     * @throws BusinessException 通道不存在 / 名称已存在 / 扩展参数不合法
     */
    @Transactional
    public ChannelVO updateChannel(Long id, ChannelUpdateRequest request) {
        AiChannel existing = channelMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(ErrorCode.AI_CHANNEL_NOT_FOUND, id);
        }
        if (!existing.getName().equals(request.name())) {
            AiChannel sameName = channelMapper.selectByName(request.name());
            if (sameName != null && !sameName.getId().equals(id)) {
                throw new BusinessException(ErrorCode.AI_CHANNEL_NAME_EXISTS);
            }
        }
        AiChannel patch = new AiChannel();
        patch.setId(id);
        patch.setBrand(request.brand());
        patch.setName(request.name());
        patch.setProtocol(request.protocol());
        patch.setBaseUrl(normalizeBaseUrl(request.baseUrl()));
        patch.setSort(request.sort() == null ? DEFAULT_SORT : request.sort());
        boolean apiKeyUpdated = request.apiKey() != null && !request.apiKey().isBlank();
        if (apiKeyUpdated) {
            patch.setApiKeyCipher(apiKeyCipher.encrypt(request.apiKey()));
        }
        if (request.extParams() != null) {
            patch.setExtParams(extParamsCodec.normalizeForChannel(request.extParams()));
        }
        try {
            if (channelMapper.updateById(patch) == 0) {
                throw new BusinessException(ErrorCode.AI_CHANNEL_NOT_FOUND, id);
            }
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ErrorCode.AI_CHANNEL_NAME_EXISTS, e);
        }
        AiChannel latest = channelMapper.selectById(id);
        if (latest == null) {
            throw new BusinessException(ErrorCode.AI_CHANNEL_NOT_FOUND, id);
        }
        log.info("AI channel updated channelId={} apiKeyUpdated={}", id, apiKeyUpdated);
        return channelConverter.toVO(latest, maskApiKey(latest), latest.isApiKeyConfigured(),
                modelMapper.countByChannelId(id));
    }

    /**
     * 启用 / 停用通道；通道下存在默认模型或被智能体引用的模型时不允许停用。
     *
     * @param id     通道 ID
     * @param status 目标状态：0 停用 / 1 启用
     * @throws BusinessException 状态非法 / 通道不存在 / 通道下存在默认模型 / 模型已被智能体引用
     */
    @Transactional
    public void changeStatus(Long id, Integer status) {
        EnabledStatus target = EnabledStatus.ofCodeOrThrow(status, "status");
        if (target == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "status");
        }
        if (channelMapper.selectById(id) == null) {
            throw new BusinessException(ErrorCode.AI_CHANNEL_NOT_FOUND, id);
        }
        if (!target.isEnabled() && modelMapper.countDefaultByChannelId(id) > 0) {
            throw new BusinessException(ErrorCode.AI_CHANNEL_HAS_DEFAULT_MODEL);
        }
        if (!target.isEnabled()) {
            modelMapper.lockByChannelId(id);
            List<Long> modelIds = modelMapper.selectIdsByChannelId(id);
            if (!modelIds.isEmpty() && modelReferenceChecker.countByModelIds(modelIds) > 0) {
                log.info("AI channel disable rejected, models referenced by agent channelId={}", id);
                throw new BusinessException(ErrorCode.AI_MODEL_IN_USE_BY_AGENT);
            }
        }
        AiChannel patch = new AiChannel();
        patch.setId(id);
        patch.setStatus(target);
        if (channelMapper.updateById(patch) == 0) {
            throw new BusinessException(ErrorCode.AI_CHANNEL_NOT_FOUND, id);
        }
        log.info("AI channel status updated channelId={} status={}", id, target.code());
    }

    /**
     * 逻辑删除通道；通道下仍有未删除模型时拒绝删除。
     *
     * @param id 通道 ID
     * @throws BusinessException 通道不存在 / 通道下仍有模型
     */
    @Transactional
    public void deleteChannel(Long id) {
        if (channelMapper.selectById(id) == null) {
            throw new BusinessException(ErrorCode.AI_CHANNEL_NOT_FOUND, id);
        }
        if (modelMapper.countByChannelId(id) > 0) {
            throw new BusinessException(ErrorCode.AI_CHANNEL_NOT_EMPTY);
        }
        if (channelMapper.deleteById(id) == 0) {
            throw new BusinessException(ErrorCode.AI_CHANNEL_NOT_FOUND, id);
        }
        log.info("AI channel deleted channelId={}", id);
    }

    private String maskApiKey(AiChannel channel) {
        try {
            return apiKeyCipher.mask(channel.getApiKeyCipher());
        } catch (IllegalStateException e) {
            // 解密失败说明主密钥变更或密文损坏：不回显密文，整体按系统异常处理
            log.error("Failed to mask api key channelId={}", channel.getId(), e);
            throw new BusinessException(ErrorCode.SYSTEM_BUSY, e);
        }
    }

    private String normalizeBaseUrl(String baseUrl) {
        String normalized = baseUrl.trim();
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }
}
