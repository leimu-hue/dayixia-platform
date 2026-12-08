package com.dayixia.ai.skill.domain;

/**
 * 技能包内的文本资源。
 *
 * @param path    相对技能根的路径，{@code /} 分隔
 * @param content UTF-8 字节（已去 BOM）
 * @param size    字节数
 */
public record SkillFileContent(String path, byte[] content, int size) {

    /**
     * 由路径与内容构造，字节数取内容长度。
     *
     * @param path    相对路径
     * @param content UTF-8 字节
     * @return 资源
     */
    public static SkillFileContent of(String path, byte[] content) {
        return new SkillFileContent(path, content, content.length);
    }
}
