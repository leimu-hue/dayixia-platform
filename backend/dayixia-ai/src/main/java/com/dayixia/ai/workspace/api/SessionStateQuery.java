package com.dayixia.ai.workspace.api;

import com.dayixia.ai.workspace.api.model.SessionStateRef;

import java.util.Collection;
import java.util.Map;

/**
 * 会话状态批量查询契约；不校验属主，缺失视为已删除或不存在。
 */
public interface SessionStateQuery {

    /**
     * 按会话 ID 集合查询未删除会话的状态。
     *
     * @param sessionIds 会话 ID 集合
     * @return 会话 ID 到状态的映射；入参为空返回空映射
     */
    Map<Long, SessionStateRef> findStates(Collection<Long> sessionIds);
}
