package com.dayixia.ai.skill.api.model;

/**
 * 技能版本中的资源文件摘要。
 *
 * @param path   资源相对路径
 * @param size   文件字节数
 * @param sha256 文件 SHA-256 摘要
 */
public record SkillVersionFileVO(String path, Integer size, String sha256) {
}
