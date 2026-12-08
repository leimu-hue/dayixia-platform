package com.dayixia.ai.skill.api.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 远程导入入参。
 *
 * @param url       GitHub 仓库 / tree / blob / raw 地址，或 HTTPS 的 zip / md 直链
 * @param ref       分支 / 标签 / 提交，优先于 URL 中的值
 * @param path      仓库内技能子路径，优先于 URL 中的值
 * @param overwrite 是否覆盖同名技能，null 视为 false
 */
public record SkillRemoteImportRequest(
        @NotBlank @Size(max = 512) String url,
        @Size(max = 128) String ref,
        @Size(max = 255) String path,
        Boolean overwrite) {
}
