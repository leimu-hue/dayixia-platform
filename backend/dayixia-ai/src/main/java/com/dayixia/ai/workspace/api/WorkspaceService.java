package com.dayixia.ai.workspace.api;

/**
 * 用户工作区懒创建契约。
 */
public interface WorkspaceService {

    /**
     * 取得或懒创建当前用户的唯一未删除工作区。
     *
     * @param ownerUserId 用户 ID
     * @return 工作区主键
     */
    Long getOrCreateWorkspaceId(Long ownerUserId);
}
