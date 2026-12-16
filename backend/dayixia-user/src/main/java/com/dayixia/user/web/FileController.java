package com.dayixia.user.web;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.Result;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.user.api.FileStorage;
import com.dayixia.user.api.model.AvatarContent;
import com.dayixia.user.api.model.AvatarUploadVO;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

/**
 * 头像上传与头像文件读取接口。
 *
 * <p>上传校验文件类型与大小，资源 ID 由服务端生成；读取接口匿名开放
 * （浏览器图片标签无法携带请求头），只接受正整数资源 ID。
 */
@RestController
@RequestMapping
@RequiredArgsConstructor
public class FileController {

    /**
     * 头像上传大小限制：单张不超过 2MB。
     */
    private static final long MAX_AVATAR_SIZE = 2 * 1024 * 1024;

    private final FileStorage fileStorage;

    /**
     * 上传头像图片，返回资源 ID 与匿名访问 URL。
     */
    @PostMapping("/api/user/avatar")
    public Result<AvatarUploadVO> uploadAvatar(@RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "file");
        }
        if (file.getSize() > MAX_AVATAR_SIZE) {
            throw new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED);
        }
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SYSTEM_BUSY, e);
        }
        Long resourceId = fileStorage.storeAvatar(file.getOriginalFilename(), content);
        return Result.ok(new AvatarUploadVO(resourceId, "/api/files/avatars/" + resourceId));
    }

    /**
     * 读取头像图片文件（匿名可访问）。
     */
    @GetMapping("/api/files/avatars/{resourceId}")
    public void serveAvatar(@PathVariable("resourceId") Long resourceId,
                            HttpServletResponse response) throws IOException {
        AvatarContent avatar = fileStorage.loadAvatar(resourceId);
        response.setContentType(avatar.contentType());
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setContentLength(avatar.content().length);
        response.getOutputStream().write(avatar.content());
    }

}
