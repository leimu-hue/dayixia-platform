package com.dayixia.ai.workspace.api.model;

import java.util.List;

/**
 * 当前快照摘要与覆盖边界之后的完整回合历史项。
 *
 * @param summaryContent 当前生效快照摘要；无快照为空串
 * @param items          已按时间顺序选出的历史项
 */
public record ChatHistoryWindow(String summaryContent, List<HistoryMessage> items) {
}
