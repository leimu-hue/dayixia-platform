package com.dayixia.user.impl.security.token;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.user.api.enums.AuthTokenStatus;
import com.dayixia.user.api.enums.RevokeReason;
import com.dayixia.user.config.AuthProperties;
import com.dayixia.user.domain.RotateResult;
import com.dayixia.user.entity.SysAuthToken;
import com.dayixia.user.entity.SysUser;
import com.dayixia.user.mapper.SysAuthTokenMapper;
import com.dayixia.user.mapper.UserMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/**
 * 刷新令牌生命周期（签发、轮换、整族吊销、按用户吊销的唯一出入口）。
 *
 * <p>明文只在签发瞬间返回给调用方（写入 HttpOnly Cookie），库中仅存 SHA-256 摘要；
 * 轮换以「条件更新有效→已作废」保证单活，更新落败或命中已作废记录即判定重放并整族吊销。
 */
@Slf4j
@Component
public class RefreshTokenService {

    /**
     * 明文随机字节数：32 字节熵，Base64 后 43 字符。
     */
    private static final int TOKEN_BYTES = 32;

    /**
     * 明文长度上限：仅用于拒绝明显非法的输入，正常值固定 43 字符。
     */
    private static final int MAX_RAW_TOKEN_LENGTH = 512;

    /**
     * 来源地址列长（兼容 IPv6 文本形式）。
     */
    private static final int MAX_CLIENT_IP_LENGTH = 45;

    /**
     * 客户端标识列长。
     */
    private static final int MAX_USER_AGENT_LENGTH = 255;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final SysAuthTokenMapper authTokenMapper;
    private final UserMapper userMapper;
    private final AuthProperties authProperties;
    private final Clock clock;

    @Autowired
    public RefreshTokenService(SysAuthTokenMapper authTokenMapper, UserMapper userMapper,
                               AuthProperties authProperties) {
        this(authTokenMapper, userMapper, authProperties, Clock.systemDefaultZone());
    }

    // 仅测试可见：注入固定时钟，避免过期边界用例依赖真实时间
    RefreshTokenService(SysAuthTokenMapper authTokenMapper, UserMapper userMapper,
                        AuthProperties authProperties, Clock clock) {
        this.authTokenMapper = authTokenMapper;
        this.userMapper = userMapper;
        this.authProperties = authProperties;
        this.clock = clock;
    }

    /**
     * 生成明文令牌：32 字节安全随机数，URL 安全 Base64 无填充（43 字符）。
     */
    private static String generateRawToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * 计算令牌摘要：SHA-256 转十六进制小写，定长 64 字符。
     *
     * @param rawToken 令牌明文
     * @return 摘要
     */
    static String digest(String rawToken) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm must be available", e);
        }
    }

    private static String truncate(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim();
        return trimmed.length() <= maxLength ? trimmed : trimmed.substring(0, maxLength);
    }

    /**
     * 签发新族的刷新令牌（登录、注册）。
     *
     * @param userId    用户 ID
     * @param clientIp  客户端地址
     * @param userAgent 客户端标识
     * @return 刷新令牌明文
     * @throws BusinessException 持久层写入失败
     */
    public String issue(Long userId, String clientIp, String userAgent) {
        return issue(userId, UUID.randomUUID().toString(), clientIp, userAgent);
    }

    /**
     * 校验并轮换刷新令牌（续期）。
     *
     * <p>拒绝分支（过期标记、重放整族吊销）的写操作必须在抛出业务异常后依然提交，
     * 否则吊销记录会随事务回滚一起丢失，因此对 {@link BusinessException} 显式不做回滚。
     *
     * @param rawToken  刷新令牌明文（来自 Cookie）
     * @param clientIp  客户端地址
     * @param userAgent 客户端标识
     * @return 轮换结果（所属账号 + 新刷新令牌明文）
     * @throws BusinessException 摘要不存在、已过期、已作废或并发落败（统一按续期凭据无效拒绝）
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public RotateResult rotate(String rawToken, String clientIp, String userAgent) {
        if (rawToken == null || rawToken.isBlank() || rawToken.length() > MAX_RAW_TOKEN_LENGTH) {
            throw new BusinessException(ErrorCode.REFRESH_TOKEN_INVALID);
        }
        SysAuthToken record = authTokenMapper.selectByTokenHash(digest(rawToken));
        if (record == null) {
            throw new BusinessException(ErrorCode.REFRESH_TOKEN_INVALID);
        }
        // 过期判定优先于状态判定：过期令牌先标记再拒绝，避免反复探测被误判为重放
        if (record.isExpired(LocalDateTime.now(clock))) {
            authTokenMapper.revokeActive(record.getId(), RevokeReason.EXPIRED);
            throw new BusinessException(ErrorCode.REFRESH_TOKEN_INVALID);
        }
        if (!record.isActive()) {
            revokeFamilyQuietly(record.getFamilyId(), RevokeReason.REUSE);
            throw new BusinessException(ErrorCode.REFRESH_TOKEN_INVALID);
        }
        if (authTokenMapper.revokeActive(record.getId(), RevokeReason.ROTATE) == 0) {
            // 并发续期只有一个请求能更新成功，落败方按重放处理，宁可误杀不可双活
            revokeFamilyQuietly(record.getFamilyId(), RevokeReason.REUSE);
            throw new BusinessException(ErrorCode.REFRESH_TOKEN_INVALID);
        }
        SysUser user = userMapper.selectProfileById(record.getUserId());
        if (user == null) {
            throw new BusinessException(ErrorCode.REFRESH_TOKEN_INVALID);
        }
        String newRefreshToken = issue(record.getUserId(), record.getFamilyId(), clientIp, userAgent);
        log.info("Refresh token rotated userId={} familyId={}", record.getUserId(), record.getFamilyId());
        return new RotateResult(user, newRefreshToken);
    }

    /**
     * 按明文反查并作废整个令牌族（登出）。
     *
     * @param rawToken 刷新令牌明文（来自 Cookie），可为空
     * @param reason   作废原因
     * @return true 表示命中记录并已按族作废；false 表示未命中，调用方按用户级撤销兜底
     */
    public boolean revokeByRawToken(String rawToken, RevokeReason reason) {
        if (rawToken == null || rawToken.isBlank() || rawToken.length() > MAX_RAW_TOKEN_LENGTH) {
            return false;
        }
        SysAuthToken record;
        try {
            record = authTokenMapper.selectByTokenHash(digest(rawToken));
        } catch (DataAccessException e) {
            log.warn("Failed to look up refresh token for revocation reason={}", reason.code(), e);
            return false;
        }
        if (record == null) {
            return false;
        }
        revokeFamilyQuietly(record.getFamilyId(), reason);
        return true;
    }

    /**
     * 按用户批量作废有效刷新令牌（改密、禁用、登出兜底）。
     *
     * @param userId 用户 ID
     * @param reason 作废原因
     */
    public void revokeAllByUser(Long userId, RevokeReason reason) {
        if (userId == null) {
            return;
        }
        try {
            int affected = authTokenMapper.revokeActiveByUser(userId, reason);
            log.info("Refresh tokens revoked by user userId={} reason={} affected={}",
                    userId, reason.code(), affected);
        } catch (DataAccessException e) {
            // 吊销失败不阻断主流程（改密、禁用本身已完成），仅记录待人工排查
            log.warn("Failed to revoke refresh tokens by user userId={} reason={}", userId, reason.code(), e);
        }
    }

    private String issue(Long userId, String familyId, String clientIp, String userAgent) {
        String rawToken = generateRawToken();
        SysAuthToken record = new SysAuthToken();
        record.setUserId(userId);
        record.setTokenHash(digest(rawToken));
        record.setFamilyId(familyId);
        record.setStatus(AuthTokenStatus.ACTIVE);
        record.setRevokeReason(RevokeReason.NONE);
        record.setClientIp(truncate(clientIp, MAX_CLIENT_IP_LENGTH));
        record.setUserAgent(truncate(userAgent, MAX_USER_AGENT_LENGTH));
        record.setExpireTime(LocalDateTime.now(clock).plusSeconds(authProperties.refreshTokenExpireSeconds()));
        // 令牌由登录链路写入，无登录态可依，审计字段取所属用户
        record.setCreateUserId(userId);
        record.setUpdateUserId(userId);
        try {
            authTokenMapper.insert(record);
        } catch (DataAccessException e) {
            log.error("Failed to persist refresh token userId={} familyId={}", userId, familyId, e);
            throw new BusinessException(ErrorCode.SYSTEM_BUSY, e);
        }
        return rawToken;
    }

    private void revokeFamilyQuietly(String familyId, RevokeReason reason) {
        if (familyId == null || familyId.isBlank()) {
            return;
        }
        try {
            int affected = authTokenMapper.revokeActiveByFamily(familyId, reason);
            log.info("Refresh token family revoked familyId={} reason={} affected={}",
                    familyId, reason.code(), affected);
        } catch (DataAccessException e) {
            if (reason == RevokeReason.REUSE) {
                // 重放检测后的整族吊销失败意味着止损未生效，属安全控制降级，需 ERROR 级别留痕
                log.error("Failed to revoke refresh token family after replay detection familyId={}", familyId, e);
                return;
            }
            log.warn("Failed to revoke refresh token family familyId={} reason={}", familyId, reason.code(), e);
        }
    }
}
