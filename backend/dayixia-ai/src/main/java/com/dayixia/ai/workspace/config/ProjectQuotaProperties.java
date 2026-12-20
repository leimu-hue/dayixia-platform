package com.dayixia.ai.workspace.config;

/**
 * 项目配额配置。
 *
 * @param maxPerUser             每用户未删除项目上限
 * @param maxSessionsPerProject  每项目未删除会话上限
 * @param maxDataBytes           项目目录总大小上限（字节）
 */
public record ProjectQuotaProperties(Integer maxPerUser, Integer maxSessionsPerProject, Long maxDataBytes) {

    private static final int DEFAULT_MAX_PER_USER = 20;
    private static final int DEFAULT_MAX_SESSIONS = 50;
    private static final long DEFAULT_MAX_DATA_BYTES = 104_857_600L;

    public ProjectQuotaProperties {
        maxPerUser = maxPerUser == null || maxPerUser <= 0 ? DEFAULT_MAX_PER_USER : maxPerUser;
        maxSessionsPerProject = maxSessionsPerProject == null || maxSessionsPerProject <= 0
                ? DEFAULT_MAX_SESSIONS : maxSessionsPerProject;
        maxDataBytes = maxDataBytes == null || maxDataBytes <= 0 ? DEFAULT_MAX_DATA_BYTES : maxDataBytes;
    }
}
