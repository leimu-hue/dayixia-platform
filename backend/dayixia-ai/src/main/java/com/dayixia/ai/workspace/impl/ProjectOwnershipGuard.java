package com.dayixia.ai.workspace.impl;

import com.dayixia.ai.workspace.entity.AiProject;
import com.dayixia.ai.workspace.entity.AiWorkspace;
import com.dayixia.ai.workspace.mapper.AiProjectMapper;
import com.dayixia.ai.workspace.mapper.AiWorkspaceMapper;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;

/**
 * 工作区领域共用的项目归属校验。
 */
final class ProjectOwnershipGuard {

    private ProjectOwnershipGuard() {
    }

    /**
     * 校验项目存在且归属于指定用户。
     *
     * @param ownerUserId   当前用户 ID
     * @param projectId     项目 ID
     * @param projectMapper 项目 Mapper
     * @param workspaceMapper 工作区 Mapper
     * @param requireLogin  是否要求登录用户 ID 合法
     * @return 已校验的项目
     */
    static AiProject requireOwned(Long ownerUserId, Long projectId, AiProjectMapper projectMapper,
                                  AiWorkspaceMapper workspaceMapper, boolean requireLogin) {
        if (requireLogin && (ownerUserId == null || ownerUserId <= 0)) {
            throw new BusinessException(ErrorCode.NOT_LOGGED_IN);
        }
        AiProject project = projectId == null ? null : projectMapper.selectById(projectId);
        if (project == null) {
            throw new BusinessException(ErrorCode.PROJECT_NOT_FOUND);
        }
        AiWorkspace workspace = workspaceMapper.selectById(project.getWorkspaceId());
        if (workspace == null || ownerUserId == null || !ownerUserId.equals(workspace.getOwnerUserId())) {
            throw new BusinessException(ErrorCode.PROJECT_NOT_FOUND);
        }
        return project;
    }
}
