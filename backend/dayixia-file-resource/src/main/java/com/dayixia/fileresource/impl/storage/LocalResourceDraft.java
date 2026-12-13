package com.dayixia.fileresource.impl.storage;

import com.dayixia.fileresource.api.model.ResourceDraft;
import com.dayixia.fileresource.api.model.ResourceMetadata;

import java.io.IOException;
import java.io.OutputStream;

/**
 * 草稿句柄的实现：只暴露资源 id、元数据与内容流，不暴露物理位置。
 */
final class LocalResourceDraft implements ResourceDraft {

    private final Long resourceId;
    private final ResourceMetadata metadata;
    private final TrackingOutputStream output;

    LocalResourceDraft(Long resourceId, ResourceMetadata metadata, OutputStream output) {
        this.resourceId = resourceId;
        this.metadata = metadata;
        this.output = new TrackingOutputStream(output);
    }

    @Override
    public Long resourceId() {
        return resourceId;
    }

    @Override
    public OutputStream content() {
        return output;
    }

    @Override
    public ResourceMetadata metadata() {
        return metadata;
    }

    boolean isClosed() {
        return output.isClosed();
    }

    void closeOutput() throws IOException {
        output.close();
    }
}
