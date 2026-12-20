package com.dayixia.server.chat.model;

import com.dayixia.ai.workspace.api.model.MessageVO;

import java.util.List;

/**
 * 发送消息结果：本轮新增消息列表（按时间正序）。
 *
 * @param messages 本轮消息
 */
public record MessageSendResult(List<MessageVO> messages) {
}
