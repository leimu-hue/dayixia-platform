package com.dayixia.common.enums;

/**
 * 持有者凭证授予领域。
 *
 * <p>每个领域对应一组业务领取场景，租约时长由服务入口的统一授予实现集中维护；
 * 新增持有者场景时先扩展本枚举，再补齐授予实现的领域映射。
 */
public enum ClaimDomain {

    /**
     * 会话生成互斥：每轮发送请求抢占会话生成标志。
     */
    SESSION_GENERATING,

    /**
     * 项目导入任务：提交、恢复与租约接管。
     */
    PROJECT_IMPORT,

    /**
     * 项目目录清理任务：到期已删除项目逐条领取。
     */
    PROJECT_DATA_PURGE,

    /**
     * 文件资源清理任务：到期待删除资源逐条领取。
     */
    FILE_RESOURCE_CLEANUP,

    /**
     * 技能暂存终态批次清理任务：清理登记与索引删除逐条领取。
     */
    SKILL_STAGING_CLEANUP
}
