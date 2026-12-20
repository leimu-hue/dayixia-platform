package com.dayixia.ai.workspace.api.model;

/**
 * 项目文本文件预览结果。
 *
 * @param path      相对项目根的文件路径
 * @param content   文本内容
 * @param truncated 是否被截断
 */
public record TextPreview(String path, String content, boolean truncated) {
}
