package com.dayixia.ai.skill.domain;

import com.dayixia.ai.skill.api.enums.SkillSourceType;

/**
 * 取源结果：技能包字节与可落库的来源信息。
 *
 * @param bytes      技能包字节（ZIP 或 Markdown）
 * @param filename   合成文件名，供解析器判断单文件技能
 * @param sourceType 来源类型
 * @param sourceUrl  来源地址（不含查询串）；上传为空串
 * @param sourceRef  实际分支 / 标签 / 提交；上传为空串
 * @param sourcePath 仓库内子路径；上传为空串
 */
public record SkillSourcePayload(byte[] bytes, String filename, SkillSourceType sourceType, String sourceUrl,
                                 String sourceRef, String sourcePath) {
}
