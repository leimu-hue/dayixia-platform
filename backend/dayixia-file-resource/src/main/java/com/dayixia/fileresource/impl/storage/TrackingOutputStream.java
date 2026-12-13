package com.dayixia.fileresource.impl.storage;

import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;

/**
 * 记录关闭状态的输出流包装，供提交时判断草稿是否已写完。
 */
final class TrackingOutputStream extends FilterOutputStream {

    private volatile boolean closed;

    TrackingOutputStream(OutputStream output) {
        super(output);
    }

    @Override
    public void close() throws IOException {
        if (closed) {
            return;
        }
        super.close();
        closed = true;
    }

    boolean isClosed() {
        return closed;
    }
}
