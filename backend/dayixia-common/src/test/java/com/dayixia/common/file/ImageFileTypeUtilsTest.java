package com.dayixia.common.file;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 图片文件类型识别工具测试。
 */
class ImageFileTypeUtilsTest {

    private static final byte[] PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1};
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1};
    private static final byte[] WEBP = {0x52, 0x49, 0x46, 0x46, 1, 2, 3, 4, 0x57, 0x45, 0x42, 0x50, 1};

    @Test
    void detectContentTypeRecognizesSupportedImages() {
        assertThat(ImageFileTypeUtils.detectContentType(PNG)).contains("image/png");
        assertThat(ImageFileTypeUtils.detectContentType(JPEG)).contains("image/jpeg");
        assertThat(ImageFileTypeUtils.detectContentType(WEBP)).contains("image/webp");
    }

    @Test
    void detectContentTypeRejectsUnknownOrIncompleteContent() {
        assertThat(ImageFileTypeUtils.detectContentType(null)).isEmpty();
        assertThat(ImageFileTypeUtils.detectContentType(new byte[0])).isEmpty();
        assertThat(ImageFileTypeUtils.detectContentType("not-an-image".getBytes())).isEmpty();
        assertThat(ImageFileTypeUtils.detectContentType(new byte[]{0x52, 0x49, 0x46, 0x46})).isEmpty();
    }

    @Test
    void contentTypeForSuffixMapsAllowedSuffixes() {
        assertThat(ImageFileTypeUtils.contentTypeForSuffix("png")).contains("image/png");
        assertThat(ImageFileTypeUtils.contentTypeForSuffix("JPG")).contains("image/jpeg");
        assertThat(ImageFileTypeUtils.contentTypeForSuffix("jpeg")).contains("image/jpeg");
        assertThat(ImageFileTypeUtils.contentTypeForSuffix("webp")).contains("image/webp");
        assertThat(ImageFileTypeUtils.contentTypeForSuffix("gif")).isEmpty();
        assertThat(ImageFileTypeUtils.contentTypeForSuffix(null)).isEmpty();
    }
}
