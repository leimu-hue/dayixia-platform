package com.dayixia.ai.skill.domain;

import com.dayixia.ai.skill.api.enums.SkillSourceType;

/**
 * 来源元数据：随批次保存，提交时复制到正式技能记录。
 *
 * <p>不承载来源包内容：取源结果已落盘到暂存区，按批次标识读取；批次级扫描根 {@code scanRoot}
 * 只描述本次扫描范围，技能级来源路径由候选索引单独保存，两者不是同一层级。
 *
 * @param sourceType 来源类型
 * @param sourceUrl  归一化来源地址（不含查询串）；上传为空串
 * @param sourceRef  实际分支 / 标签 / 提交；上传与直链为空串
 * @param scanRoot   批次级扫描根：GITHUB 为仓库内子目录，URL 直链为包内子目录；空串表示来源根
 */
public record SkillSourcePayload(SkillSourceType sourceType, String sourceUrl, String sourceRef, String scanRoot) {

    /**
     * 规范化空值为空串，避免空串与 null 两种「未设置」。
     */
    public SkillSourcePayload {
        sourceUrl = sourceUrl == null ? "" : sourceUrl;
        sourceRef = sourceRef == null ? "" : sourceRef;
        scanRoot = scanRoot == null ? "" : scanRoot;
    }
}
