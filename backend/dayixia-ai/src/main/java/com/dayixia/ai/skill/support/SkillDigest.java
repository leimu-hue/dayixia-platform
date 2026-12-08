package com.dayixia.ai.skill.support;

import com.dayixia.ai.skill.domain.SkillFileContent;
import com.dayixia.ai.skill.domain.SkillPackage;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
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
    private static final char SEPARATOR = '\0';
    /**
     * 摘要算法。
     */
    private static final String ALGORITHM = "SHA-256";

    private SkillDigest() {
    }

    /**
     * 计算技能包摘要。
     *
     * @param pkg 技能包
     * @return 64 位小写十六进制
     */
    public static String compute(SkillPackage pkg) {
        MessageDigest digest = newDigest();
        update(digest, pkg.frontmatter().name());
        update(digest, pkg.content());
        List<SkillFileContent> sorted = pkg.files().stream()
                .sorted(Comparator.comparing(SkillFileContent::path))
                .toList();
        for (SkillFileContent file : sorted) {
            update(digest, file.path());
            update(digest, sha256(file.content()));
        }
        return hex(digest.digest());
    }

    /**
     * 计算文本内容摘要（按 UTF-8 编码后取摘要）。
     *
     * @param content 文本内容
     * @return 64 位小写十六进制
     */
    public static String sha256(String content) {
        return sha256(content.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 计算内容摘要。
     *
     * @param content 字节内容
     * @return 64 位小写十六进制
     */
    public static String sha256(byte[] content) {
        return hex(newDigest().digest(content));
    }

    private static void update(MessageDigest digest, String value) {
        digest.update(value.getBytes(StandardCharsets.UTF_8));
        digest.update((byte) SEPARATOR);
    }

    private static MessageDigest newDigest() {
        try {
            return MessageDigest.getInstance(ALGORITHM);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required by the JDK", e);
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder builder = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            builder.append(Character.forDigit((value >> 4) & 0xF, 16));
            builder.append(Character.forDigit(value & 0xF, 16));
        }
        return builder.toString();
    }
}
