package com.dayixia.user.impl.security.token;

import java.util.Date;

import com.dayixia.user.api.model.UserPrincipal;

/**
 * 凭证细节模型：登录态 + 凭证唯一标识 + 签发时间。
 *
 * <p>唯一标识与签发时间允许为空（升级前签发的存量凭证无此字段）。
 */
public record TokenDetail(UserPrincipal principal, String tokenId, Date issuedAt) {
}
