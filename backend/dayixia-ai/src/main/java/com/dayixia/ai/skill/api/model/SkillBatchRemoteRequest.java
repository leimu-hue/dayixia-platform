package com.dayixia.ai.skill.api.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 远程准备入参。
 *
 * @param url  GitHub 仓库 / tree / blob / raw 地址，或 HTTPS 的 .zip / SKILL.md 直链
 * @param ref  分支 / 标签 / 提交，优先于 URL 中的值
 * @param path 来源内子目录，作为取源与扫描根（GITHUB 为仓库内子目录，URL 直链为包内子目录），
 *             优先于 URL 中的值；留空从来源根扫描，单文件直链忽略
 */
public record SkillBatchRemoteRequest(
        @NotBlank @Size(max = 512) String url,
        @Size(max = 128) String ref,
        @Size(max = 255) String path) {
}
