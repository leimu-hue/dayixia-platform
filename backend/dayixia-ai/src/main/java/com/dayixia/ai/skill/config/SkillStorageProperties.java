package com.dayixia.ai.skill.config;

import com.dayixia.fileresource.api.model.ResourceLocation;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 技能资源在统一文件资源存储中的业务相对位置。
 */
@ConfigurationProperties(prefix = "dayixia.ai.skill.storage")
public record SkillStorageProperties(String relativePath) {

    public SkillStorageProperties {
        relativePath = relativePath == null || relativePath.isBlank() ? "skill" : relativePath.trim();
        relativePath = new ResourceLocation(relativePath).relativePath();
    }

    public ResourceLocation versionLocation() {
        return new ResourceLocation(relativePath + "/version");
    }

    public ResourceLocation packageLocation() {
        return new ResourceLocation(relativePath + "/package");
    }

    public ResourceLocation stagingLocation() {
        return new ResourceLocation(relativePath + "/staging");
    }
}
