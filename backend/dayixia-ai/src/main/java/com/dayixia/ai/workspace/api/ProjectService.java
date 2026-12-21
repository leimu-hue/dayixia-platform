package com.dayixia.ai.workspace.api;

import com.dayixia.ai.channel.api.model.ChannelAccessIdentity;
import com.dayixia.ai.workspace.api.model.*;
import com.dayixia.common.PageResult;

import java.io.InputStream;
import java.util.List;

/**
 * 项目领域契约。
 */
public interface ProjectService {

    /**
     * 创建空白项目并初始化默认进行中会话。
     *
     * @param ownerUserId 项目属主用户 ID
     * @param identity    当前身份快照
     * @param command     创建命令
     * @return 项目详情
     */
    ProjectDetail createBlank(Long ownerUserId, ChannelAccessIdentity identity, ProjectCreateCommand command);

    /**
     * 上传 zip 创建项目，校验魔数与大小后异步导入初始内容。
     *
     * @param ownerUserId 项目属主用户 ID
     * @param identity    当前身份快照
     * @param command     创建命令
     * @param zip         zip 输入流
     * @param zipBytes    zip 字节数
     * @return 项目详情
     */
    ProjectDetail createWithZip(Long ownerUserId, ChannelAccessIdentity identity, ProjectZipCommand command,
                                InputStream zip, long zipBytes);

    /**
     * 通过 GitHub 公开仓库链接创建项目，并异步下载导入初始内容。
     *
     * @param ownerUserId 项目属主用户 ID
     * @param identity    当前身份快照
     * @param command     GitHub 创建命令
     * @return 项目详情
     */
    ProjectDetail createWithGithub(Long ownerUserId, ChannelAccessIdentity identity, ProjectGithubCommand command);

    /**
     * 按当前身份查询可用入口渠道。
     *
     * @param identity 当前身份快照
     * @return 可用入口渠道选项列表
     */
    List<ProjectChannelOption> listEntryChannels(ChannelAccessIdentity identity);

    /**
     * 分页查询当前用户的项目，支持名称关键字。
     *
     * @param ownerUserId 项目属主用户 ID
     * @param query       分页查询条件
     * @return 项目摘要分页结果
     */
    PageResult<ProjectSummary> listOwned(Long ownerUserId, ProjectPageQuery query);

    /**
     * 查询当前用户拥有的项目详情。
     *
     * @param ownerUserId 项目属主用户 ID
     * @param projectId   项目 ID
     * @return 项目详情
     */
    ProjectDetail getOwned(Long ownerUserId, Long projectId);

    /**
     * 修改项目名称与描述。
     *
     * @param ownerUserId 项目属主用户 ID
     * @param projectId   项目 ID
     * @param command     修改命令
     * @return 修改后的项目详情
     */
    ProjectDetail rename(Long ownerUserId, Long projectId, ProjectUpdateCommand command);

    /**
     * 逻辑删除项目及其会话，并登记项目目录待清理状态；重复删除幂等。
     *
     * @param ownerUserId 项目属主用户 ID
     * @param projectId   项目 ID
     */
    void delete(Long ownerUserId, Long projectId);

    /**
     * 重试失败的项目初始内容导入。
     *
     * @param ownerUserId 项目属主用户 ID
     * @param projectId   项目 ID
     * @return 重置为导入中的项目详情
     */
    ProjectDetail retryImport(Long ownerUserId, Long projectId);

    /**
     * 管理端分页查询全部项目，可按属主用户筛选。
     *
     * @param query             分页查询条件
     * @param ownerUserIdFilter 属主用户 ID 过滤条件，可为 null
     * @return 管理端项目分页行
     */
    PageResult<AdminProjectRow> listAll(ProjectPageQuery query, Long ownerUserIdFilter);

    /**
     * 管理端只读查询项目详情与会话列表，不组装消息内容。
     *
     * @param projectId 项目 ID
     * @return 管理端项目详情
     */
    AdminProjectDetail getAny(Long projectId);

    /**
     * 恢复超时未完成的项目导入任务。
     */
    void recoverInterruptedImports();

    /**
     * 批量清理到期项目目录。
     *
     * @param batchSize 单批最多处理数量
     * @return 实际处理数量
     */
    int purgeDueProjects(int batchSize);
}
