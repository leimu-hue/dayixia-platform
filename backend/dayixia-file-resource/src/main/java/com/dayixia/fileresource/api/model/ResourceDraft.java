package com.dayixia.fileresource.api.model;

import java.io.OutputStream;

/**
 * 未提交资源的只写句柄，不暴露物理存储位置。
 */
public interface ResourceDraft {

    Long resourceId();

    OutputStream content();

    ResourceMetadata metadata();
}
