package com.dayixia.user.web;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.Result;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.user.api.FileStorage;
import com.dayixia.user.api.model.AvatarUploadVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 头像上传与读取接口测试（对应测试计划 2.10）。
 */
@ExtendWith(MockitoExtension.class)
class FileControllerTest {

    private static final int MB = 1024 * 1024;

    @Mock
    private FileStorage fileStorage;

    private FileController fileController;

    @BeforeEach
    void setUp() {
        fileController = new FileController(fileStorage);
    }

    @Test
    void uploadAvatar_success_returnsUrl() {
        when(fileStorage.storeAvatar(eq("jpg"), any())).thenReturn("/api/files/avatars/abc.jpg");

        Result<AvatarUploadVO> result = fileController.uploadAvatar(
                new MockMultipartFile("file", "我的头像.测试.jpg", "image/jpeg", new byte[MB]));

        assertThat(result.code()).isZero();
        assertThat(result.data().url()).isEqualTo("/api/files/avatars/abc.jpg");
        verify(fileStorage).storeAvatar(eq("jpg"), any());
    }

    @Test
    void uploadAvatar_exactlyTwoMegabytes_accepted() {
        when(fileStorage.storeAvatar(eq("png"), any())).thenReturn("/api/files/avatars/abc.png");

        Result<AvatarUploadVO> result = fileController.uploadAvatar(
                new MockMultipartFile("file", "a.png", "image/png", new byte[2 * MB]));

        assertThat(result.code()).isZero();
    }

    @Test
    void uploadAvatar_overSize_rejected() {
        assertThatThrownBy(() -> fileController.uploadAvatar(
                new MockMultipartFile("file", "a.jpg", "image/jpeg", new byte[2 * MB + 1])))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FILE_SIZE_EXCEEDED));
    }

    @Test
    void uploadAvatar_unsupportedType_rejected() {
        assertThatThrownBy(() -> fileController.uploadAvatar(
                new MockMultipartFile("file", "a.gif", "image/gif", new byte[10])))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FILE_TYPE_NOT_SUPPORTED));
        assertThatThrownBy(() -> fileController.uploadAvatar(
                new MockMultipartFile("file", "a.txt", "text/plain", new byte[10])))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FILE_TYPE_NOT_SUPPORTED));
    }

    @Test
    void uploadAvatar_emptyFile_rejected() {
        assertThatThrownBy(() -> fileController.uploadAvatar(
                new MockMultipartFile("file", "a.jpg", "image/jpeg", new byte[0])))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
    }

    @Test
    void serveAvatar_writesBytesAndContentType() throws IOException {
        when(fileStorage.loadAvatar("abc.png")).thenReturn("image-bytes".getBytes(StandardCharsets.UTF_8));
        MockHttpServletResponse response = new MockHttpServletResponse();

        fileController.serveAvatar("abc.png", response);

        assertThat(response.getContentType()).isEqualTo("image/png");
        assertThat(response.getContentAsByteArray()).isEqualTo("image-bytes".getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void serveAvatar_jpegContentType() throws IOException {
        when(fileStorage.loadAvatar("abc.jpeg")).thenReturn(new byte[]{1});
        MockHttpServletResponse response = new MockHttpServletResponse();

        fileController.serveAvatar("abc.jpeg", response);

        assertThat(response.getContentType()).isEqualTo("image/jpeg");
    }
}
