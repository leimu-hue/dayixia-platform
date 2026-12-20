package com.dayixia.ai.runtime.api;

import com.dayixia.ai.runtime.api.model.ChatRoundRequest;
import com.dayixia.ai.runtime.api.model.ChatRoundResult;

/**
 * 一轮对话运行时契约。
 */
public interface ChatRoundRunner {

    /**
     * 执行一轮模型与工具循环。
     *
     * @param request 一轮对话运行时请求
     * @return 有序步骤与逐次调用用量
     */
    ChatRoundResult run(ChatRoundRequest request);
}
