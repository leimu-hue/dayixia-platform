package com.dayixia.fileresource.impl.storage;

import java.io.InputStream;
import java.io.OutputStream;

/**
 * 存储后端的最小读写删除契约。
 */
public interface ResourceBackend {

    String type();

    OutputStream openWrite(String storageKey);

    InputStream open(String storageKey);

    long size(String storageKey);

    void delete(String storageKey);
}
