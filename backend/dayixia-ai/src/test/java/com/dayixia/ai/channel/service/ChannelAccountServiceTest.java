package com.dayixia.ai.channel.service;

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
import com.dayixia.ai.support.ExtParamsCodec;
import com.dayixia.ai.channel.api.enums.ChannelType;
import com.dayixia.ai.channel.support.ChannelTypeCatalog;
import com.dayixia.ai.support.crypto.SecretCipher;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.PageResult;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 渠道账号管理行为测试（对应测试计划 2.4–2.6）。
 */
@ExtendWith(MockitoExtension.class)
class ChannelAccountServiceTest {

    @Mock
    private AiChannelAccountMapper accountMapper;
    @Mock
    private ChannelCredentialCodec credentialCodec;
    @Mock
    private ExtParamsCodec extParamsCodec;
    @Mock
    private SecretCipher secretCipher;
    @Mock
    private ChannelAccountConverter accountConverter;
    @Mock
    private ChannelAccountReferenceChecker referenceChecker;
    @Mock
    private ChannelAccountBindingLookup bindingLookup;
    @Mock
    private ChannelAccountBindingCommand bindingCommand;

    private final ChannelTypeCatalog typeCatalog = new ChannelTypeCatalog();
    private ChannelAccountService service;

    @BeforeEach
    void setUp() {
        service = new ChannelAccountService(accountMapper, typeCatalog, credentialCodec, extParamsCodec,
                secretCipher, accountConverter, referenceChecker, bindingLookup, bindingCommand);
        lenient().when(extParamsCodec.decode(any())).thenReturn(Map.of());
    }

    @Test
    void pageNormalizesParamsAndFillsBindingSummary() {
        AiChannelAccount account = account(2L, "QQ", "bot-1", EnabledStatus.ENABLED);
        account.setCredentialConfigured(true);
        Page<AiChannelAccount> page = new Page<>(1, 10);
        page.setRecords(List.of(account));
        page.setTotal(1);
        when(accountMapper.selectPageByCondition(any(), eq(ChannelType.QQ), eq(EnabledStatus.ENABLED), eq("bot")))
                .thenReturn(page);
        when(referenceChecker.countActiveByChannelAccountIds(anyCollection())).thenReturn(Map.of(2L, 1L));
        when(bindingLookup.findBoundAgents(anyCollection()))
                .thenReturn(Map.of(2L, new BoundAgentSummary(7L, "代码助手")));
        ChannelAccountVO vo = vo(2L);
        when(accountConverter.toVO(any(), any(ChannelTypeDescriptor.class), eq(true), anyMap(), eq(true),
                nullable(BoundAgentSummary.class))).thenReturn(vo);

        PageResult<ChannelAccountVO> result = service.page(
                new ChannelAccountPageQuery(0, null, " qq ", 1, " bot "));

        assertThat(result.page()).isEqualTo(1);
        assertThat(result.size()).isEqualTo(10);
        assertThat(result.list()).containsExactly(vo);
    }

    @Test
    void pageRejectsUnknownType() {
        assertThatThrownBy(() -> service.page(new ChannelAccountPageQuery(1, 10, "WECHAT", null, null)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CHANNEL_TYPE_INVALID));
    }

    @Test
    void pageRejectsInvalidStatus() {
        assertThatThrownBy(() -> service.page(new ChannelAccountPageQuery(1, 10, null, 2, null)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
    }

    @Test
    void detailRejectsMissingAccount() {
        when(accountMapper.selectDetailById(9L)).thenReturn(null);

        assertThatThrownBy(() -> service.detail(9L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CHANNEL_ACCOUNT_NOT_FOUND));
    }

    @Test
    void createPlatformAccountIsProtected() {
        ChannelAccountCreateRequest request = new ChannelAccountCreateRequest(
                "PLATFORM", "platform-default", null, null, null, 0);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CHANNEL_ACCOUNT_BUILT_IN_PROTECTED));
    }

    @Test
    void createUnknownTypeIsRejected() {
        ChannelAccountCreateRequest request = new ChannelAccountCreateRequest(
                "WECHAT", "bot-1", null, null, null, 0);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CHANNEL_TYPE_INVALID));
    }

    @Test
    void createDuplicateAccountKeyIsRejected() {
        when(accountMapper.existsByTypeAndKey(ChannelType.QQ, "bot-1", null)).thenReturn(true);
        ChannelAccountCreateRequest request = new ChannelAccountCreateRequest(
                "QQ", "bot-1", null, Map.of("appId", "a", "appSecret", "s"), null, 0);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CHANNEL_ACCOUNT_KEY_EXISTS));
    }

    @Test
    void createEncryptsCredentialAndUsesDefaults() {
        when(credentialCodec.normalize(anyMap(), any())).thenReturn("{\"appId\":\"a\"}");
        when(secretCipher.encrypt("{\"appId\":\"a\"}")).thenReturn("cipher");
        when(extParamsCodec.normalizeForChannelAccount(null)).thenReturn("{}");
        when(extParamsCodec.decode("{}")).thenReturn(Map.of());
        doAnswer(invocation -> {
            AiChannelAccount inserted = invocation.getArgument(0);
            inserted.setId(5L);
            return 1;
        }).when(accountMapper).insert(any(AiChannelAccount.class));
        ChannelAccountVO vo = vo(5L);
        when(accountConverter.toVO(any(), any(ChannelTypeDescriptor.class), eq(true), anyMap(), eq(false),
                nullable(BoundAgentSummary.class))).thenReturn(vo);
        ChannelAccountCreateRequest request = new ChannelAccountCreateRequest(
                "QQ", " bot-1 ", null, Map.of("appId", "a", "appSecret", "s"), null, null);

        ChannelAccountVO result = service.create(request);

        assertThat(result).isEqualTo(vo);
        ArgumentCaptor<AiChannelAccount> captor = ArgumentCaptor.forClass(AiChannelAccount.class);
        verify(accountMapper).insert(captor.capture());
        AiChannelAccount inserted = captor.getValue();
        assertThat(inserted.getChannelType()).isEqualTo(ChannelType.QQ);
        assertThat(inserted.getAccountKey()).isEqualTo("bot-1");
        assertThat(inserted.getDisplayName()).isEqualTo("bot-1");
        assertThat(inserted.getCredentialCipher()).isEqualTo("cipher");
        assertThat(inserted.getSort()).isZero();
        assertThat(inserted.getStatus()).isEqualTo(EnabledStatus.ENABLED);
    }

    @Test
    void createDuplicateKeyFromDatabaseIsMapped() {
        when(credentialCodec.normalize(anyMap(), any())).thenReturn("{}");
        when(extParamsCodec.normalizeForChannelAccount(null)).thenReturn("{}");
        when(secretCipher.encrypt(anyString())).thenReturn("cipher");
        when(accountMapper.insert(any(AiChannelAccount.class))).thenThrow(new DuplicateKeyException("dup"));
        ChannelAccountCreateRequest request = new ChannelAccountCreateRequest(
                "QQ", "bot-1", "机器人", Map.of("appId", "a", "appSecret", "s"), null, 0);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CHANNEL_ACCOUNT_KEY_EXISTS));
    }

    @Test
    void updatePlatformAccountIsProtected() {
        when(accountMapper.selectActiveById(1L))
                .thenReturn(account(1L, "PLATFORM", "platform-default", EnabledStatus.ENABLED));

        assertThatThrownBy(() -> service.update(1L,
                new ChannelAccountUpdateRequest("name", null, null, null)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CHANNEL_ACCOUNT_BUILT_IN_PROTECTED));
    }

    @Test
    void updateWithNullCredentialKeepsCipherAndOtherFields() {
        AiChannelAccount existing = account(2L, "QQ", "bot-1", EnabledStatus.ENABLED);
        existing.setDisplayName("old");
        existing.setExtParams("{\"a\":1}");
        when(accountMapper.selectActiveById(2L)).thenReturn(existing);
        when(accountMapper.updateById(any(AiChannelAccount.class))).thenReturn(1);
        when(accountMapper.selectDetailById(2L)).thenReturn(existing);
        when(referenceChecker.countActiveByChannelAccountId(2L)).thenReturn(0L);
        ChannelAccountVO vo = vo(2L);
        when(accountConverter.toVO(any(), any(ChannelTypeDescriptor.class), eq(false), anyMap(), eq(false),
                nullable(BoundAgentSummary.class))).thenReturn(vo);

        service.update(2L, new ChannelAccountUpdateRequest(null, null, null, null));

        ArgumentCaptor<AiChannelAccount> captor = ArgumentCaptor.forClass(AiChannelAccount.class);
        verify(accountMapper).updateById(captor.capture());
        assertThat(captor.getValue().getCredentialCipher()).isNull();
        assertThat(captor.getValue().getExtParams()).isNull();
        assertThat(captor.getValue().getSort()).isNull();
        verify(secretCipher, never()).encrypt(anyString());
    }

    @Test
    void updateWithEmptyCredentialForRequiredTypeIsRejected() {
        when(accountMapper.selectActiveById(2L))
                .thenReturn(account(2L, "QQ", "bot-1", EnabledStatus.ENABLED));

        assertThatThrownBy(() -> service.update(2L,
                new ChannelAccountUpdateRequest(null, Map.of(), null, null)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CHANNEL_CREDENTIAL_INVALID));
        verify(accountMapper, never()).updateById(any(AiChannelAccount.class));
    }

    @Test
    void changeStatusRejectsInvalidValue() {
        assertThatThrownBy(() -> service.changeStatus(2L, 2))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
    }

    @Test
    void deleteBoundAccountIsRejected() {
        when(accountMapper.selectActiveById(2L))
                .thenReturn(account(2L, "QQ", "bot-1", EnabledStatus.ENABLED));
        when(referenceChecker.countActiveByChannelAccountId(2L)).thenReturn(1L);

        assertThatThrownBy(() -> service.delete(2L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CHANNEL_ACCOUNT_BOUND));
        verify(accountMapper, never()).deleteById(anyLong());
    }

    @Test
    void setBindingRejectsDisabledAccount() {
        AiChannelAccount disabled = account(2L, "QQ", "bot-1", EnabledStatus.DISABLED);
        when(accountMapper.selectActiveById(2L)).thenReturn(disabled);

        assertThatThrownBy(() -> service.setAgentBinding(2L, new ChannelAccountBindingRequest(7L, true)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CHANNEL_ACCOUNT_NOT_AVAILABLE));
        verify(bindingCommand, never()).bind(anyLong(), anyLong());
    }

    @Test
    void unbindIsAllowedWhenAccountDisabled() {
        AiChannelAccount disabled = account(2L, "QQ", "bot-1", EnabledStatus.DISABLED);
        when(accountMapper.selectActiveById(2L)).thenReturn(disabled);

        service.setAgentBinding(2L, new ChannelAccountBindingRequest(null, false));

        verify(bindingCommand).unbind(2L);
    }

    private AiChannelAccount account(Long id, String type, String key, EnabledStatus status) {
        AiChannelAccount account = new AiChannelAccount();
        account.setId(id);
        account.setChannelType(ChannelType.ofCode(type));
        account.setAccountKey(key);
        account.setDisplayName(key);
        account.setStatus(status);
        account.setSort(0);
        return account;
    }

    private ChannelAccountVO vo(Long id) {
        return new ChannelAccountVO(id, "QQ", "bot-1", "bot-1", 1, 0, false, true, true,
                Map.of(), false, null, null, "", "");
    }
}
