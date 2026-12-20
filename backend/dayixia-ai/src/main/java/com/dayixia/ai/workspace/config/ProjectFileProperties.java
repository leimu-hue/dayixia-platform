package com.dayixia.ai.workspace.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 项目文件预览限制配置。
 *
 * @param maxTextBytes    文本预览最大字节数
 * @param textExtensions  允许文本预览的扩展名
 * @param imageExtensions 允许原始预览的图片扩展名
 */
public record ProjectFileProperties(Long maxTextBytes, List<String> textExtensions, List<String> imageExtensions) {

    private static final long DEFAULT_MAX_TEXT_BYTES = 2_097_152L;
    private static final List<String> DEFAULT_TEXT_EXTENSIONS = List.of(
            "md", "markdown", "txt", "json", "yaml", "yml", "csv", "tsv", "xml", "html",
            "css", "js", "ts", "tsx", "jsx", "java", "py", "go", "sql", "sh", "properties");
    private static final List<String> DEFAULT_IMAGE_EXTENSIONS =
            List.of("png", "jpg", "jpeg", "gif", "webp");

    public ProjectFileProperties {
        maxTextBytes = maxTextBytes == null || maxTextBytes <= 0 ? DEFAULT_MAX_TEXT_BYTES : maxTextBytes;
        textExtensions = extensions(textExtensions, DEFAULT_TEXT_EXTENSIONS);
        imageExtensions = extensions(imageExtensions, DEFAULT_IMAGE_EXTENSIONS);
    }

    private static List<String> extensions(List<String> values, List<String> fallback) {
        if (values == null || values.isEmpty()) {
            return fallback;
        }
        List<String> normalized = new ArrayList<>();
        for (String value : values) {
            if (value == null) {
                continue;
            }
            String ext = value.trim().toLowerCase(Locale.ROOT);
            if (ext.startsWith(".")) {
                ext = ext.substring(1);
            }
            if (!ext.isBlank() && !normalized.contains(ext)) {
                normalized.add(ext);
            }
        }
        return normalized.isEmpty() ? fallback : List.copyOf(normalized);
    }
}
