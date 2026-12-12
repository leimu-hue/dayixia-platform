package com.dayixia.ai.channel.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.dayixia.ai.channel.api.ChannelAccountBindingCommand;
import com.dayixia.ai.channel.api.ChannelAccountBindingLookup;
import com.dayixia.ai.channel.api.ChannelAccountReferenceChecker;
import com.dayixia.ai.channel.api.model.BoundAgentSummary;
import com.dayixia.ai.channel.api.model.ChannelAccountBindingRequest;
import com.dayixia.ai.channel.api.model.ChannelAccountCreateRequest;
import com.dayixia.ai.channel.api.model.ChannelAccountPageQuery;
import com.dayixia.ai.channel.api.model.ChannelAccountUpdateRequest;
import com.dayixia.ai.channel.api.model.ChannelAccountVO;
import com.dayixia.ai.channel.api.model.ChannelTypeDescriptor;
import com.dayixia.ai.channel.converter.ChannelAccountConverter;
import com.dayixia.ai.channel.entity.AiChannelAccount;
import com.dayixia.ai.channel.mapper.AiChannelAccountMapper;
import com.dayixia.ai.channel.support.ChannelCredentialCodec;
import com.dayixia.ai.channel.api.enums.ChannelType;
import com.dayixia.ai.channel.support.ChannelTypeCatalog;
import com.dayixia.ai.support.ExtParamsCodec;
import com.dayixia.ai.support.crypto.SecretCipher;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.PageParams;
import com.dayixia.common.PageResult;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 渠道账号管理（具体类，不建接口）。
 *
 * <p>负责类型与凭证校验、凭证加密、扩展参数校验、平台账号保护与绑定引用保护；
 * 任何日志都不记录凭证、扩展参数原文与主密钥。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChannelAccountService {

    private static final int DEFAULT_SORT = 0;
    private static final int MIN_SORT = 0;
    private static final int MAX_SORT = 9999;
    private static final int MAX_ACCOUNT_KEY = 128;
    private static final int MAX_DISPLAY_NAME = 128;
    private static final int MAX_KEYWORD = 64;

    private final AiChannelAccountMapper accountMapper;
    private final ChannelTypeCatalog typeCatalog;
    private final ChannelCredentialCodec credentialCodec;
    private final ExtParamsCodec extParamsCodec;
    private final SecretCipher secretCipher;
    private final ChannelAccountConverter accountConverter;
    private final ChannelAccountReferenceChecker referenceChecker;
    private final ChannelAccountBindingLookup bindingLookup;
    private final ChannelAccountBindingCommand bindingCommand;

    /**
     * 分页查询渠道账号。
     *
     * @param query 查询条件
     * @return 分页结果
     * @throws BusinessException 类型、状态或关键字不合法
     */
    @Transactional(readOnly = true)
    public PageResult<ChannelAccountVO> page(ChannelAccountPageQuery query) {
        PageParams params = PageParams.normalize(query.page(), query.size());
        EnabledStatus status = parseStatus(query.status());
        ChannelType channelType = null;
        if (query.channelType() != null && !query.channelType().isBlank()) {
            ChannelTypeDescriptor descriptor = requireType(query.channelType());
            channelType = ChannelType.ofCode(descriptor.type());
        }
        String keyword = normalizeKeyword(query.keyword());
        IPage<AiChannelAccount> page = accountMapper.selectPageByCondition(
                new Page<>(params.page(), params.size()), channelType, status, keyword);
        List<AiChannelAccount> records = page.getRecords();
        List<Long> ids = records.stream().map(AiChannelAccount::getId).toList();
        Map<Long, Long> bindingCounts = ids.isEmpty() ? Map.of() : referenceChecker.countActiveByChannelAccountIds(ids);
        Map<Long, BoundAgentSummary> boundAgents = ids.isEmpty() ? Map.of() : bindingLookup.findBoundAgents(ids);
        List<ChannelAccountVO> list = records.stream()
                .map(account -> toVO(account,
                        bindingCounts.getOrDefault(account.getId(), 0L) > 0,
                        boundAgents.get(account.getId())))
                .toList();
        return new PageResult<>(page.getTotal(), params.page(), params.size(), list);
    }

    /**
     * 查询渠道账号详情。
     *
     * @param id 渠道账号 ID
     * @return 渠道账号详情
     * @throws BusinessException 账号不存在
     */
    @Transactional(readOnly = true)
    public ChannelAccountVO detail(Long id) {
        AiChannelAccount account = accountMapper.selectDetailById(id);
        if (account == null) {
            throw new BusinessException(ErrorCode.CHANNEL_ACCOUNT_NOT_FOUND, id);
        }
        long bindingCount = referenceChecker.countActiveByChannelAccountId(id);
        BoundAgentSummary boundAgent = bindingCount > 0
                ? bindingLookup.findBoundAgents(List.of(id)).get(id) : null;
        return toVO(account, bindingCount > 0, boundAgent);
    }

    /**
     * 新建渠道账号：类型必须可管理，账号标识同类型唯一，凭证按描述符校验后加密。
     *
     * @param request 新建入参
     * @return 新建账号详情
     * @throws BusinessException 类型不合法 / 平台账号只读 / 账号标识冲突 / 凭证不合法
     */
    @Transactional
    public ChannelAccountVO create(ChannelAccountCreateRequest request) {
        ChannelTypeDescriptor descriptor = requireType(request.channelType());
        if (descriptor.builtIn() || !descriptor.manageable()) {
            throw new BusinessException(ErrorCode.CHANNEL_ACCOUNT_BUILT_IN_PROTECTED, request.channelType());
        }
        String accountKey = normalizeAccountKey(request.accountKey(), descriptor);
        ChannelType channelType = ChannelType.ofCode(descriptor.type());
        if (accountMapper.existsByTypeAndKey(channelType, accountKey, null)) {
            throw new BusinessException(ErrorCode.CHANNEL_ACCOUNT_KEY_EXISTS, accountKey);
        }
        String displayName = normalizeDisplayName(request.displayName(), accountKey);
        int sort = request.sort() == null ? DEFAULT_SORT : validateSort(request.sort());
        String credentialJson = credentialCodec.normalize(request.credential(), descriptor);
        String credentialCipher = encryptCredential(credentialJson);

        AiChannelAccount account = new AiChannelAccount();
        account.setChannelType(channelType);
        account.setAccountKey(accountKey);
        account.setDisplayName(displayName);
        account.setStatus(EnabledStatus.ENABLED);
        account.setCredentialCipher(credentialCipher);
        account.setExtParams(extParamsCodec.normalizeForChannelAccount(request.extParams()));
        account.setSort(sort);
        try {
            accountMapper.insert(account);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ErrorCode.CHANNEL_ACCOUNT_KEY_EXISTS, e, accountKey);
        }
        log.info("Channel account created accountId={} channelType={} credentialConfigured={}",
                account.getId(), descriptor.type(), !credentialCipher.isBlank());
        return toVO(account, false, null);
    }

    /**
     * 编辑渠道账号：类型与账号标识不可变；凭证 null 保持、空对象按必填规则校验。
     *
     * @param id      渠道账号 ID
     * @param request 编辑入参
     * @return 更新后的账号详情
     * @throws BusinessException 账号不存在 / 平台账号只读 / 凭证不合法 / 参数不合法
     */
    @Transactional
    public ChannelAccountVO update(Long id, ChannelAccountUpdateRequest request) {
        accountMapper.lockById(id);
        AiChannelAccount existing = accountMapper.selectActiveById(id);
        if (existing == null) {
            throw new BusinessException(ErrorCode.CHANNEL_ACCOUNT_NOT_FOUND, id);
        }
        ChannelTypeDescriptor descriptor = requireType(existing.getChannelType().code());
        if (descriptor.builtIn() || !descriptor.manageable()) {
            throw new BusinessException(ErrorCode.CHANNEL_ACCOUNT_BUILT_IN_PROTECTED, id);
        }
        AiChannelAccount patch = new AiChannelAccount();
        patch.setId(id);
        if (request.displayName() != null) {
            patch.setDisplayName(normalizeDisplayName(request.displayName(), existing.getAccountKey()));
        }
        boolean credentialUpdated = request.credential() != null;
        if (credentialUpdated) {
            patch.setCredentialCipher(applyCredential(request.credential(), descriptor));
        }
        if (request.extParams() != null) {
            patch.setExtParams(extParamsCodec.normalizeForChannelAccount(request.extParams()));
        }
        if (request.sort() != null) {
            patch.setSort(validateSort(request.sort()));
        }
        if (accountMapper.updateById(patch) == 0) {
            throw new BusinessException(ErrorCode.CHANNEL_ACCOUNT_NOT_FOUND, id);
        }
        log.info("Channel account updated accountId={} credentialUpdated={}", id, credentialUpdated);
        return detail(id);
    }

    /**
     * 启用 / 停用渠道账号；停用不检查绑定，平台账号不允许启停。
     *
     * @param id     渠道账号 ID
     * @param status 目标状态：0-停用，1-启用
     * @throws BusinessException 状态非法 / 账号不存在 / 平台账号只读
     */
    @Transactional
    public void changeStatus(Long id, Integer status) {
        EnabledStatus target = parseStatus(status);
        if (target == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "status");
        }
        accountMapper.lockById(id);
        AiChannelAccount existing = accountMapper.selectActiveById(id);
        if (existing == null) {
            throw new BusinessException(ErrorCode.CHANNEL_ACCOUNT_NOT_FOUND, id);
        }
        assertManageable(existing, id);
        AiChannelAccount patch = new AiChannelAccount();
        patch.setId(id);
        patch.setStatus(target);
        if (accountMapper.updateById(patch) == 0) {
            throw new BusinessException(ErrorCode.CHANNEL_ACCOUNT_NOT_FOUND, id);
        }
        log.info("Channel account status updated accountId={} status={}", id, target.code());
    }

    /**
     * 逻辑删除渠道账号；平台账号与存在有效智能体绑定的账号禁止删除。
     *
     * @param id 渠道账号 ID
     * @throws BusinessException 账号不存在 / 平台账号只读 / 账号被绑定
     */
    @Transactional
    public void delete(Long id) {
        accountMapper.lockById(id);
        AiChannelAccount existing = accountMapper.selectActiveById(id);
        if (existing == null) {
            throw new BusinessException(ErrorCode.CHANNEL_ACCOUNT_NOT_FOUND, id);
        }
        assertManageable(existing, id);
        long bindingCount = referenceChecker.countActiveByChannelAccountId(id);
        if (bindingCount > 0) {
            log.info("Channel account delete rejected accountId={} bindingCount={}", id, bindingCount);
            throw new BusinessException(ErrorCode.CHANNEL_ACCOUNT_BOUND, id, bindingCount);
        }
        if (accountMapper.deleteById(id) == 0) {
            throw new BusinessException(ErrorCode.CHANNEL_ACCOUNT_NOT_FOUND, id);
        }
        log.info("Channel account deleted accountId={}", id);
    }

    /**
     * 设置渠道账号的智能体绑定；绑定校验与落库由智能体模块完成。
     *
     * @param id      渠道账号 ID
     * @param request 绑定入参
     * @throws BusinessException 账号不存在 / 账号未启用 / 智能体不可用
     */
    public void setAgentBinding(Long id, ChannelAccountBindingRequest request) {
        if (request.bound() == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "bound");
        }
        // 不在此处锁账号行：绑定命令按「智能体 → 渠道账号」顺序加锁，避免反向加锁
        AiChannelAccount existing = accountMapper.selectActiveById(id);
        if (existing == null) {
            throw new BusinessException(ErrorCode.CHANNEL_ACCOUNT_NOT_FOUND, id);
        }
        if (request.bound()) {
            if (request.agentId() == null) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "agentId");
            }
            if (!existing.isEnabled()) {
                throw new BusinessException(ErrorCode.CHANNEL_ACCOUNT_NOT_AVAILABLE, id);
            }
            bindingCommand.bind(id, request.agentId());
            log.info("Channel account bound accountId={} agentId={}", id, request.agentId());
            return;
        }
        bindingCommand.unbind(id);
        log.info("Channel account unbound accountId={}", id);
    }

    private ChannelAccountVO toVO(AiChannelAccount account, boolean bound, BoundAgentSummary boundAgent) {
        ChannelTypeDescriptor descriptor = descriptorOf(account.getChannelType());
        return accountConverter.toVO(account, descriptor, account.isCredentialConfigured(),
                extParamsCodec.decode(account.getExtParams()), bound, boundAgent);
    }

    private ChannelTypeDescriptor requireType(String channelType) {
        return typeCatalog.find(channelType)
                .orElseThrow(() -> new BusinessException(ErrorCode.CHANNEL_TYPE_INVALID, channelType));
    }

    private ChannelTypeDescriptor descriptorOf(ChannelType channelType) {
        return typeCatalog.find(channelType.code()).orElseGet(() -> new ChannelTypeDescriptor(
                channelType.code(), channelType.code(), false, false, false, ".*", List.of()));
    }

    private void assertManageable(AiChannelAccount account, Long id) {
        ChannelTypeDescriptor descriptor = requireType(account.getChannelType().code());
        if (descriptor.builtIn() || !descriptor.manageable()) {
            throw new BusinessException(ErrorCode.CHANNEL_ACCOUNT_BUILT_IN_PROTECTED, id);
        }
    }

    private String normalizeAccountKey(String accountKey, ChannelTypeDescriptor descriptor) {
        String normalized = accountKey == null ? "" : accountKey.trim();
        if (normalized.isEmpty() || normalized.length() > MAX_ACCOUNT_KEY
                || !Pattern.matches(descriptor.accountKeyPattern(), normalized)) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "accountKey");
        }
        return normalized;
    }

    private String normalizeDisplayName(String displayName, String accountKey) {
        String normalized = displayName == null ? "" : displayName.trim();
        if (normalized.isEmpty()) {
            return accountKey;
        }
        if (normalized.length() > MAX_DISPLAY_NAME) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "displayName");
        }
        return normalized;
    }

    private int validateSort(int sort) {
        if (sort < MIN_SORT || sort > MAX_SORT) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "sort");
        }
        return sort;
    }

    private String normalizeKeyword(String keyword) {
        if (keyword == null) {
            return null;
        }
        String normalized = keyword.trim();
        if (normalized.isEmpty()) {
            return null;
        }
        if (normalized.length() > MAX_KEYWORD) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "keyword");
        }
        return normalized;
    }

    private EnabledStatus parseStatus(Integer status) {
        if (status == null) {
            return null;
        }
        EnabledStatus parsed = EnabledStatus.ofCode(status);
        if (parsed == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "status");
        }
        return parsed;
    }

    private String applyCredential(Map<String, String> credential, ChannelTypeDescriptor descriptor) {
        if (credential.isEmpty()) {
            if (descriptor.credentialRequired()) {
                throw new BusinessException(ErrorCode.CHANNEL_CREDENTIAL_INVALID);
            }
            return "";
        }
        return encryptCredential(credentialCodec.normalize(credential, descriptor));
    }

    private String encryptCredential(String credentialJson) {
        if (credentialJson == null || credentialJson.isBlank()) {
            return "";
        }
        try {
            return secretCipher.encrypt(credentialJson);
        } catch (IllegalStateException e) {
            log.error("Failed to encrypt channel credential", e);
            throw new BusinessException(ErrorCode.CHANNEL_CREDENTIAL_CIPHER_ERROR, e);
        }
    }
}
