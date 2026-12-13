package com.dayixia.user.api.model;

/**
 * 头像上传结果：资源 ID 与匿名访问 URL。
 */
public record AvatarUploadVO(Long resourceId, String url) {
}
