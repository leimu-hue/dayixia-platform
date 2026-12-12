package com.dayixia.fileresource.api;

/**
 * 由 server 调度入口触发通用资源清理。
 */
public interface ResourceCleanupRunner {

    int cleanOneRound();
}
