package com.dayixia.ai.skill.api.model;

/**
 * 技能资源索引出参。
 *
 * @param path   相对技能根的路径，{@code /} 分隔
 * @param size   UTF-8 字节数
 * @param sha256 内容摘要
 */
public record SkillFileVO(String path, Integer size, String sha256) {
}
