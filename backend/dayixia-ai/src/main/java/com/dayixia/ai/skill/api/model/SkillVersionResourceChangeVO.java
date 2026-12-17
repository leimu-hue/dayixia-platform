package com.dayixia.ai.skill.api.model;

/**
 * 版本对比中单个资源文件的变化。
 *
 * @param path       资源相对路径
 * @param change     变化类型
 * @param baseSize   基准版本中的字节数
 * @param targetSize 目标版本中的字节数
 */
public record SkillVersionResourceChangeVO(String path, String change, Integer baseSize, Integer targetSize) {
}
