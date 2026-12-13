package com.dayixia.fileresource.api.model;

import java.util.regex.Pattern;

/**
 * 调用方声明的业务相对位置，不包含物理存储路径。
 */
public record ResourceLocation(String relativePath) {

    private static final Pattern SEGMENT = Pattern.compile("[A-Za-z0-9._-]+");
    private static final int MAX_LENGTH = 200;

    public ResourceLocation {
        if (relativePath == null) {
            throw new IllegalArgumentException("relativePath must not be null");
        }
        relativePath = relativePath.trim();
        while (relativePath.endsWith("/")) {
            relativePath = relativePath.substring(0, relativePath.length() - 1);
        }
        if (relativePath.isEmpty() || relativePath.length() > MAX_LENGTH || relativePath.startsWith("/")) {
            throw new IllegalArgumentException("Invalid relative path");
        }
        for (String segment : relativePath.split("/", -1)) {
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)
                    || !SEGMENT.matcher(segment).matches()) {
                throw new IllegalArgumentException("Invalid relative path");
            }
        }
    }
}
