package com.dayixia.ai.workspace.api.model;

import java.util.List;

/**
 * 消息游标分页结果。
 *
 * @param list         当前页消息，按时间正序
 * @param hasMore      是否还有更早消息
 * @param nextBeforeId 下一页游标（当前页最早消息 ID）；无更多数据时为 null
 */
public record MessagePage(List<MessageVO> list, boolean hasMore, Long nextBeforeId) {
}
