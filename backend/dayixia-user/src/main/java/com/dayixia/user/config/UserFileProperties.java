package com.dayixia.user.config;

import com.dayixia.fileresource.api.model.ResourceLocation;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 用户上传文件在统一资源服务中的业务相对位置。
 */
@ConfigurationProperties(prefix = "dayixia.user.file")
public record UserFileProperties(String relativePath) {

    public UserFileProperties {
        relativePath = relativePath == null || relativePath.isBlank() ? "user" : relativePath.trim();
        relativePath = new ResourceLocation(relativePath).relativePath();
    }

    public ResourceLocation avatarLocation() {
        return new ResourceLocation(relativePath + "/avatar");
    }
}
