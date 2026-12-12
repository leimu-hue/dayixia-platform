package com.dayixia.fileresource.api.model;

import java.util.regex.Pattern;

/**
 * 不透明、URL 安全的资源引用。业务模块只能整体保存和传递引用。
 */
public record ResourceRef(String value) {

    private static final Pattern FORMAT = Pattern.compile("[A-Za-z0-9_-]{22,64}");

    public ResourceRef {
        if (value == null || !FORMAT.matcher(value).matches()) {
            throw new IllegalArgumentException("Invalid resource reference");
        }
    }

    public static ResourceRef fromString(String value) {
        return new ResourceRef(value);
    }

    @Override
    public String toString() {
        return value;
    }
}
