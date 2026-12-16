package com.dayixia.user.web;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.Result;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.user.api.FileStorage;
import com.dayixia.user.api.model.AvatarContent;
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
import static org.mockito.Mockito.*;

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
    void uploadAvatar_success_returnsResourceIdAndUrl() {
        when(fileStorage.storeAvatar(eq("我的头像.测试.jpg"), any())).thenReturn(101L);

        Result<AvatarUploadVO> result = fileController.uploadAvatar(
                new MockMultipartFile("file", "我的头像.测试.jpg", "image/jpeg", new byte[MB]));

        assertThat(result.code()).isZero();
        assertThat(result.data().resourceId()).isEqualTo(101L);
        assertThat(result.data().url()).isEqualTo("/api/files/avatars/101");
        verify(fileStorage).storeAvatar(eq("我的头像.测试.jpg"), any());
    }

    @Test
    void uploadAvatar_exactlyTwoMegabytes_accepted() {
        when(fileStorage.storeAvatar(eq("a.png"), any())).thenReturn(102L);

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
    void uploadAvatar_unsupportedTypeIsRejectedByStorageAdapter() {
        doThrow(new BusinessException(ErrorCode.FILE_TYPE_NOT_SUPPORTED)).when(fileStorage)
                .storeAvatar(eq("a.gif"), any());
        assertThatThrownBy(() -> fileController.uploadAvatar(
                new MockMultipartFile("file", "a.gif", "image/gif", new byte[10])))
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
        when(fileStorage.loadAvatar(101L))
                .thenReturn(new AvatarContent("image-bytes".getBytes(StandardCharsets.UTF_8), "image/png"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        fileController.serveAvatar(101L, response);

        assertThat(response.getContentType()).isEqualTo("image/png");
        assertThat(response.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(response.getContentAsByteArray()).isEqualTo("image-bytes".getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void serveAvatar_jpegContentType() throws IOException {
        when(fileStorage.loadAvatar(102L)).thenReturn(new AvatarContent(new byte[]{1}, "image/jpeg"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        fileController.serveAvatar(102L, response);

        assertThat(response.getContentType()).isEqualTo("image/jpeg");
    }

    @Test
    void serveAvatar_nonPositiveIdIsRejectedByStorage() {
        doThrow(new BusinessException(ErrorCode.FILE_NOT_FOUND)).when(fileStorage).loadAvatar(0L);

        assertThatThrownBy(() -> fileController.serveAvatar(0L, new MockHttpServletResponse()))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FILE_NOT_FOUND));
    }
}
