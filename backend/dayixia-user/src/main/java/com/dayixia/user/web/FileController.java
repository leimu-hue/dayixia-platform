package com.dayixia.user.web;

import java.io.IOException;
import java.util.Locale;
import java.util.Set;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.dayixia.common.BusinessException;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.Result;
import com.dayixia.user.api.FileStorage;
import com.dayixia.user.api.annotation.RequireLogin;
import com.dayixia.user.api.model.AvatarUploadVO;

import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

/**
 * 头像上传与头像文件读取接口。
 *
 * <p>上传校验文件类型与大小，文件名由服务端生成；读取接口匿名开放
 * （浏览器图片标签无法携带请求头），文件名经白名单校验，不构成任意文件读取风险。
 */
@RestController
@RequestMapping
@RequiredArgsConstructor
public class FileController {

    /** 头像类型与大小限制：jpg / png / webp，单张不超过 2MB。 */
    private static final Set<String> ALLOWED_SUFFIXES = Set.of("jpg", "jpeg", "png", "webp");
    private static final long MAX_AVATAR_SIZE = 2 * 1024 * 1024;

    private final FileStorage fileStorage;

    /**
     * 上传头像图片，返回访问 URL（URL 随修改个人资料写入头像字段后生效）。
     */
    @PostMapping("/api/user/avatar")
    @RequireLogin
    public Result<AvatarUploadVO> uploadAvatar(@RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "file");
        }
        String suffix = suffixOf(file.getOriginalFilename());
        if (suffix == null) {
            throw new BusinessException(ErrorCode.FILE_TYPE_NOT_SUPPORTED);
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
        return Result.ok(new AvatarUploadVO(fileStorage.storeAvatar(suffix, content)));
    }

    /**
     * 读取头像图片文件（匿名可访问）。
     */
    @GetMapping("/api/files/avatars/{filename}")
    public void serveAvatar(@PathVariable("filename") String filename, HttpServletResponse response) throws IOException {
        byte[] content = fileStorage.loadAvatar(filename);
        response.setContentType(contentTypeOf(filename));
        response.getOutputStream().write(content);
    }

    private String suffixOf(String originalFilename) {
        if (originalFilename == null) {
            return null;
        }
        int index = originalFilename.lastIndexOf('.');
        if (index < 0 || index == originalFilename.length() - 1) {
            return null;
        }
        String suffix = originalFilename.substring(index + 1).toLowerCase(Locale.ROOT);
        return ALLOWED_SUFFIXES.contains(suffix) ? suffix : null;
    }

    private String contentTypeOf(String filename) {
        String lower = filename.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".png")) {
            return MediaType.IMAGE_PNG_VALUE;
        }
        if (lower.endsWith(".webp")) {
            return "image/webp";
        }
        return MediaType.IMAGE_JPEG_VALUE;
    }
}
