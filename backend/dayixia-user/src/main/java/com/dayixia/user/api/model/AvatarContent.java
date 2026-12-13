package com.dayixia.user.api.model;

/**
 * 头像内容与登记的 MIME 类型。
 */
public record AvatarContent(byte[] content, String contentType) {
}
