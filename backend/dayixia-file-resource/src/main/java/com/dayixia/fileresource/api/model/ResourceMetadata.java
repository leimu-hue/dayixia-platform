package com.dayixia.fileresource.api.model;

/**
 * 可选的通用内容元数据，不包含物理位置或业务实体标识。
 */
public record ResourceMetadata(String contentType, Long contentLength) {

    public ResourceMetadata {
        if (contentLength != null && contentLength < 0) {
            throw new IllegalArgumentException("contentLength must not be negative");
        }
        contentType = contentType == null ? "" : contentType;
    }

    public static ResourceMetadata empty() {
        return new ResourceMetadata("", null);
    }
}
