package com.dayixia.ai.workspace.impl;

import com.dayixia.ai.workspace.api.WorkspaceService;
import com.dayixia.ai.workspace.converter.WorkspaceConverter;
import com.dayixia.ai.workspace.entity.AiWorkspace;
import com.dayixia.ai.workspace.mapper.AiWorkspaceMapper;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

/**
 * 工作区懒创建实现。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WorkspaceServiceImpl implements WorkspaceService {

    private static final String DEFAULT_NAME = "个人工作区";

    private final AiWorkspaceMapper workspaceMapper;
    private final WorkspaceConverter converter;

    /**
     * 取得或懒创建当前用户的唯一未删除工作区。
     *
     * @param ownerUserId 用户 ID
     * @return 工作区主键
     */
    @Override
    public Long getOrCreateWorkspaceId(Long ownerUserId) {
        if (ownerUserId == null || ownerUserId <= 0) {
            throw new BusinessException(ErrorCode.NOT_LOGGED_IN);
        }
        AiWorkspace existing = workspaceMapper.selectActiveByOwner(ownerUserId);
        if (existing != null) {
            return existing.getId();
        }
        AiWorkspace workspace = converter.newWorkspace(ownerUserId, DEFAULT_NAME);
        try {
            workspaceMapper.insert(workspace);
            return workspace.getId();
        } catch (DuplicateKeyException e) {
            AiWorkspace concurrent = workspaceMapper.selectActiveByOwner(ownerUserId);
            if (concurrent != null) {
                return concurrent.getId();
            }
            log.error("Workspace lazy creation conflicted but re-query returned nothing ownerUserId={}",
                    ownerUserId);
            throw new BusinessException(ErrorCode.SYSTEM_BUSY, e);
        }
    }
}
