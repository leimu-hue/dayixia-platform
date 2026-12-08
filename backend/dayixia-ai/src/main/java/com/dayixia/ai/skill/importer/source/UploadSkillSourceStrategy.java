package com.dayixia.ai.skill.importer.source;

import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.config.SkillImportProperties;
import com.dayixia.ai.skill.domain.SkillSourceCommand;
import com.dayixia.ai.skill.domain.SkillSourcePayload;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Locale;
import java.util.Set;

/**
 * 本地上传来源：校验后缀与大小后读取字节。
 *
 * <p>上传来源没有来源地址，文件名不落库；不支持重新同步。
 */
@Component
@RequiredArgsConstructor
public class UploadSkillSourceStrategy implements SkillSourceStrategy {

    /**
     * 允许的上传后缀。
     */
    private static final Set<String> ALLOWED_SUFFIXES = Set.of("zip", "md", "markdown");

    private final SkillImportProperties properties;

    private static String sanitizeFilename(String originalFilename) {
        if (originalFilename == null) {
            return "";
        }
        String name = originalFilename.trim();
        int index = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        return index < 0 ? name : name.substring(index + 1);
    }

    private static String extensionOf(String filename) {
        int index = filename.lastIndexOf('.');
        return index < 0 ? "" : filename.substring(index + 1).toLowerCase(Locale.ROOT);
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
    public SkillSourcePayload fetch(SkillSourceCommand command) {
        MultipartFile file = command.file();
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "file");
        }
        String filename = sanitizeFilename(file.getOriginalFilename());
        if (!ALLOWED_SUFFIXES.contains(extensionOf(filename))) {
            throw new BusinessException(ErrorCode.FILE_TYPE_NOT_SUPPORTED);
        }
        if (file.getSize() > properties.maxPackageSize().toBytes()) {
            throw new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED);
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SKILL_IMPORT_FAILED, e, "upload");
        }
        return new SkillSourcePayload(bytes, filename, SkillSourceType.UPLOAD, "", "", "");
    }

    @Override
    public SkillSourcePayload resync(AiSkill skill) {
        throw new BusinessException(ErrorCode.SKILL_SOURCE_NOT_SYNCABLE);
    }
}
