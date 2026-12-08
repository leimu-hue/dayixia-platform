package com.dayixia.ai.skill.domain;

import com.dayixia.ai.skill.api.enums.SkillSourceType;

/**
 * 远程来源的解析结果：来源类型、可保存的来源地址与下载所需的定位信息。
 *
 * @param sourceType 来源类型（GITHUB / URL）
 * @param sourceUrl  来源地址（只含 scheme + host + path，不含查询串）
 * @param owner      GitHub 仓库所有者，非 GitHub 为空串
 * @param repo       GitHub 仓库名，非 GitHub 为空串
 * @param ref        分支 / 标签 / 提交；GitHub 仓库根地址为空表示取默认分支
 * @param path       仓库内技能子路径，可为空串
 * @param filename   合成文件名，供解析器判断单文件技能
 */
public record SkillSourceLocation(SkillSourceType sourceType, String sourceUrl, String owner, String repo,
                                  String ref, String path, String filename) {
}
