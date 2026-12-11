package com.dayixia.ai.skill.support;

import com.dayixia.ai.skill.domain.SkillFileContent;
import com.dayixia.ai.skill.domain.SkillPackage;
import com.dayixia.common.crypto.Sha256;

import java.util.Comparator;
import java.util.List;

/**
 * 技能包摘要（SHA-256）。
 *
 * <p>只覆盖不可编辑内容：名称、正文、资源路径与内容摘要；不含描述、使用提示与 metadata，
 * 否则管理员改过描述后重导同包会被误判为「无变化」，吞掉包内新描述。
 * 摘要只用于判断内容是否变化与展示，不作为安全校验。
 */
public final class SkillDigest {

    /**
     * 字段分隔符；名称与路径不允许包含该字符，因此无歧义。
     */
    private static final byte[] SEPARATOR = {0};

    private SkillDigest() {
    }

    /**
     * 计算技能包摘要。
     *
     * @param pkg 技能包
     * @return 64 位小写十六进制
     */
    public static String compute(SkillPackage pkg) {
        Sha256.Builder digest = Sha256.builder();
        update(digest, pkg.frontmatter().name());
        update(digest, pkg.content());
        List<SkillFileContent> sorted = pkg.files().stream()
                .sorted(Comparator.comparing(SkillFileContent::path))
                .toList();
        for (SkillFileContent file : sorted) {
            update(digest, file.path());
            update(digest, sha256(file.content()));
        }
        return digest.hex();
    }

    /**
     * 计算文本内容摘要（按 UTF-8 编码后取摘要）。
     *
     * @param content 文本内容
     * @return 64 位小写十六进制
     */
    public static String sha256(String content) {
        return Sha256.hex(content);
    }

    /**
     * 计算内容摘要。
     *
     * @param content 字节内容
     * @return 64 位小写十六进制
     */
    public static String sha256(byte[] content) {
        return Sha256.hex(content);
    }

    private static void update(Sha256.Builder digest, String value) {
        digest.update(value).update(SEPARATOR);
    }
}
