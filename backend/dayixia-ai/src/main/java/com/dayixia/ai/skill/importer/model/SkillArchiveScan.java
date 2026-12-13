package com.dayixia.ai.skill.importer.model;

import java.util.List;
import java.util.Map;

/**
 * ZIP 条目扫描结果。
 *
 * @param entries        保留的文本条目
 * @param ignoredFiles   忽略的系统文件数
 * @param skippedFiles   不支持的扩展名条目数
 * @param anchorContents 有界读取的锚点内容，键为原始 ZIP 条目名
 */
public record SkillArchiveScan(List<SkillArchiveEntry> entries, int ignoredFiles, int skippedFiles,
                               Map<String, SkillArchiveAnchorContent> anchorContents) {
}
