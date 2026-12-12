package com.dayixia.ai.skill.importer.source;

import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.config.SkillImportProperties;
import com.dayixia.ai.skill.domain.SkillSourceCommand;
import com.dayixia.ai.skill.domain.SkillSourceDownload;
import com.dayixia.ai.skill.domain.SkillSourcePayload;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.ai.skill.importer.SkillPaths;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;

/**
 * 本地上传来源：校验后缀与声明大小后按固定缓冲区写入暂存文件。
 *
 * <p>上传来源没有来源地址，批次只保存清洗后的文件名用于展示；不支持重新同步。
 */
@Component
@RequiredArgsConstructor
public class UploadSkillSourceStrategy implements SkillSourceStrategy {

    /**
     * 允许的上传后缀。
     */
    private static final Set<String> ALLOWED_SUFFIXES = Set.of("zip", "md", "markdown");
    /**
     * 落盘缓冲区大小。
     */
    private static final int BUFFER_SIZE = 8 * 1024;

    private final SkillImportProperties properties;

    private static String extensionOf(String filename) {
        int index = filename.lastIndexOf('.');
        return index < 0 ? "" : filename.substring(index + 1).toLowerCase(Locale.ROOT);
    }

    private static long copyLimited(InputStream input, Path target, long limit) throws IOException {
        long total = 0;
        byte[] buffer = new byte[BUFFER_SIZE];
        try (OutputStream output = Files.newOutputStream(target)) {
            int read;
            while ((read = input.read(buffer)) > 0) {
                total += read;
                if (total > limit) {
                    throw new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED);
                }
                output.write(buffer, 0, read);
            }
        }
        return total;
    }

    @Override
    public Set<SkillSourceType> types() {
        return Set.of(SkillSourceType.UPLOAD);
    }

    @Override
    public boolean supportsResync() {
        return false;
    }

    @Override
    public SkillSourceDownload fetch(SkillSourceCommand command, Path target) {
        MultipartFile file = command.file();
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "file");
        }
        String filename = SkillPaths.sanitizeFileName(file.getOriginalFilename());
        if (!ALLOWED_SUFFIXES.contains(extensionOf(filename))) {
            throw new BusinessException(ErrorCode.FILE_TYPE_NOT_SUPPORTED);
        }
        if (file.getSize() > properties.maxPackageSize().toBytes()) {
            throw new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED);
        }
        long bytes;
        try (InputStream input = file.getInputStream()) {
            bytes = copyLimited(input, target, properties.maxPackageSize().toBytes());
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SKILL_STAGING_ERROR, e, "upload");
        }
        return new SkillSourceDownload(new SkillSourcePayload(SkillSourceType.UPLOAD, "", "", ""), filename, bytes);
    }

    @Override
    public SkillSourceDownload resync(AiSkill skill, Path target) {
        throw new BusinessException(ErrorCode.SKILL_SOURCE_NOT_SYNCABLE);
    }
}
