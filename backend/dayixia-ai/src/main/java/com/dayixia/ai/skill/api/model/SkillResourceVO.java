package com.dayixia.ai.skill.api.model;

/**
 * 技能资源预览出参。
 *
 * @param path    资源相对路径
 * @param content 文本内容
 * @param size    UTF-8 字节数
 */
public record SkillResourceVO(String path, String content, Integer size) {
}
