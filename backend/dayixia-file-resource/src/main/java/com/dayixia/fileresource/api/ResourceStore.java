package com.dayixia.fileresource.api;

import com.dayixia.fileresource.api.enums.CleanupReason;
import com.dayixia.fileresource.api.model.ResourceMetadata;
import com.dayixia.fileresource.api.model.ResourceRef;

import java.io.InputStream;

/**
 * 通用二进制资源存取契约。调用方负责输入流生命周期和有界读取。
 */
public interface ResourceStore {

    ResourceRef save(InputStream content, ResourceMetadata metadata);

    InputStream openRead(ResourceRef resourceRef);

    void requestDelete(ResourceRef resourceRef, CleanupReason reason);
}
