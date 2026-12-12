package com.dayixia.ai.skill.domain;

/**
 * 取源结果：来源元数据与落盘信息。
 *
 * @param source   来源元数据
 * @param fileName 合成文件名（上传为清洗后的原始文件名），供单文件来源命名校验
 * @param bytes    来源包落盘字节数
 */
public record SkillSourceDownload(SkillSourcePayload source, String fileName, long bytes) {
}
