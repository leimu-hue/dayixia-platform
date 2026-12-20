package com.dayixia.ai.workspace.mapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dayixia.ai.workspace.entity.AiWorkspace;

/**
 * 工作区数据访问。
 */
public interface AiWorkspaceMapper extends BaseMapper<AiWorkspace> {

    default AiWorkspace selectActiveByOwner(Long ownerUserId) {
        return selectOne(new LambdaQueryWrapper<AiWorkspace>()
                .eq(AiWorkspace::getOwnerUserId, ownerUserId));
    }
}
