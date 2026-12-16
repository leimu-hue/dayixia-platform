package com.dayixia.common.file;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * 图片文件类型识别工具：按文件头魔数识别真实类型，并维护允许的文件后缀映射。
 *
 * <p>只识别低风险位图格式（PNG / JPEG / WebP）：先按固定偏移比对文件头字节，
 * 再返回登记的内容类型；不在业务代码中散落魔数与后缀映射。
 */
public final class ImageFileTypeUtils {

    private static final List<ImageFormat> FORMATS = List.of(
            new ImageFormat("image/png", Set.of("png"),
                    List.of(new Signature(0, new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A}))),
            new ImageFormat("image/jpeg", Set.of("jpg", "jpeg"),
                    List.of(new Signature(0, new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}))),
            new ImageFormat("image/webp", Set.of("webp"),
                    List.of(new Signature(0, new byte[]{0x52, 0x49, 0x46, 0x46}),
                            new Signature(8, new byte[]{0x57, 0x45, 0x42, 0x50}))));

    private ImageFileTypeUtils() {
    }

    /**
     * 按文件头魔数识别图片内容类型。
     *
     * @param content 文件字节内容，可为 null
     * @return 识别出的图片内容类型；无法识别时为空
     */
    public static Optional<String> detectContentType(byte[] content) {
        if (content == null || content.length == 0) {
            return Optional.empty();
        }
        return FORMATS.stream()
                .filter(format -> format.matches(content))
                .map(ImageFormat::contentType)
                .findFirst();
    }

    /**
     * 按允许的文件后缀返回对应的图片内容类型。
     *
     * @param suffix 文件后缀，不区分大小写，不带点
     * @return 后缀允许时返回内容类型；不在白名单内时为空
     */
    public static Optional<String> contentTypeForSuffix(String suffix) {
        if (suffix == null || suffix.isBlank()) {
            return Optional.empty();
        }
        String normalized = suffix.toLowerCase(Locale.ROOT);
        return FORMATS.stream()
                .filter(format -> format.suffixes().contains(normalized))
                .map(ImageFormat::contentType)
                .findFirst();
    }

    private static boolean startsWith(byte[] content, int offset, byte[] prefix) {
        if (content.length < offset + prefix.length) {
            return false;
        }
        for (int index = 0; index < prefix.length; index++) {
            if (content[offset + index] != prefix[index]) {
                return false;
            }
        }
        return true;
    }

    private record Signature(int offset, byte[] bytes) {
    }

    private record ImageFormat(String contentType, Set<String> suffixes, List<Signature> signatures) {

        private boolean matches(byte[] content) {
            return signatures.stream().allMatch(signature -> startsWith(content, signature.offset(), signature.bytes()));
        }
    }
}
