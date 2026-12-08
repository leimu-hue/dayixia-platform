package com.dayixia.ai.skill.storage;

import com.dayixia.ai.skill.domain.StoredPackage;

import java.util.Map;

/**
 * 技能文件存储扩展点。
 *
 * <p>数据库只保存 {@code storageKey} 与文件索引；文件内容全部经本接口读写，
 * 本地磁盘实现可整体替换为对象存储而不改数据库结构与业务代码。
 */
public interface SkillStorage {

    /**
     * 保存一个技能版本的文件集合，返回 storageKey 与统计。
     *
     * @param skillName 技能名称（kebab-case，已校验）
     * @param revision  目标版本号
     * @param files     相对路径到文本内容（写入时按 UTF-8 编码）的映射，必须包含 {@code SKILL.md}
     * @return 写入结果
     */
    StoredPackage store(String skillName, int revision, Map<String, String> files);

    /**
     * 按 storageKey + 相对路径读取文件。
     *
     * @param storageKey   技能版本目录键
     * @param relativePath 相对技能根的路径
     * @return 文件字节
     */
    byte[] read(String storageKey, String relativePath);

    /**
     * 删除一个技能版本目录；不存在视为成功。
     *
     * @param storageKey 技能版本目录键
     */
    void delete(String storageKey);
}
