package com.dayixia.ai.workspace.api.model;

import java.io.InputStream;

/**
 * 项目图片原始文件流与媒体类型。
 *
 * @param stream      原始文件输入流
 * @param contentType 媒体类型
 */
public record RawFileContent(InputStream stream, String contentType) {
}
