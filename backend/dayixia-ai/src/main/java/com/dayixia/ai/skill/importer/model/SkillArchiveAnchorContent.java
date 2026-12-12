package com.dayixia.ai.skill.importer.model;

/**
 * 有界读取到的锚点说明内容。
 *
 * @param bytes    内容字节
 * @param tooLarge 是否超过单个说明文件上限
 */
public record SkillArchiveAnchorContent(byte[] bytes, boolean tooLarge) {
}
