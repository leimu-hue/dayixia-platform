package com.dayixia.ai.support.archive.model;

/**
 * ZIP 解压结果摘要。
 *
 * @param fileCount      解压文件数
 * @param totalBytes     解压后的总字节数
 * @param strippedPrefix 从归档路径中剥离的公共顶层目录
 */
public record ArchiveExtractSummary(int fileCount, long totalBytes, String strippedPrefix) {
}
