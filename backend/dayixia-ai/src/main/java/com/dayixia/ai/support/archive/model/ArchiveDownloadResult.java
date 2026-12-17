package com.dayixia.ai.support.archive.model;

/**
 * ZIP 下载结果。
 *
 * @param resolvedRef 实际下载的分支、标签或提交；直链下载时为空串
 * @param bytes       写入目标流的压缩包字节数
 */
public record ArchiveDownloadResult(String resolvedRef, long bytes) {
}
