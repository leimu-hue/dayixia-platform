package com.dayixia.ai.skill.domain;

import java.nio.charset.StandardCharsets;

/**
 * 技能包内的文本资源。
 *
 * @param path    相对技能根的路径，{@code /} 分隔
 * @param content 文本内容（已按严格 UTF-8 解码、去 BOM）
 * @param size    UTF-8 字节数
 */
public record SkillFileContent(String path, String content, int size) {

    /**
     * 由路径与文本构造，字节数按 UTF-8 计算。
     *
     * @param path    相对路径
     * @param content 文本内容
     * @return 资源
     */
    public static SkillFileContent of(String path, String content) {
        return new SkillFileContent(path, content, content.getBytes(StandardCharsets.UTF_8).length);
    }
}
