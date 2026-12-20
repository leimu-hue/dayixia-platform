package com.dayixia.ai.workspace.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.Name;

/**
 * 项目配额、导入与文件预览配置（dayixia.ai.project.*）。
 *
 * @param quota        项目配额
 * @param importConfig 项目导入限制
 * @param file         项目文件预览限制
 */
@ConfigurationProperties(prefix = "dayixia.ai.project")
public record ProjectProperties(
        ProjectQuotaProperties quota,
        @Name("import") ProjectImportProperties importConfig,
        ProjectFileProperties file) {

    private static final ProjectQuotaProperties DEFAULT_QUOTA =
            new ProjectQuotaProperties(null, null, null);
    private static final ProjectImportProperties DEFAULT_IMPORT =
            new ProjectImportProperties(null, null, null, null, null, null, null, null, null, null, null);
    private static final ProjectFileProperties DEFAULT_FILE = new ProjectFileProperties(null, null, null);

    public ProjectProperties {
        quota = quota == null ? DEFAULT_QUOTA : quota;
        importConfig = importConfig == null ? DEFAULT_IMPORT : importConfig;
        file = file == null ? DEFAULT_FILE : file;
    }
}
