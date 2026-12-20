package com.dayixia.ai.workspace.api.model;

import java.util.List;
import java.util.Map;

/**
 * 消息出参。
 *
 * @param id             消息 ID；未落库的兜底消息为 null
 * @param type           消息类型：USER_INPUT / MODEL_OUTPUT / TOOL_RESULT / PLATFORM_NOTICE
 * @param noticeType     平台通知子类型代码；非平台通知为空串
 * @param noticeData     平台通知结构化数据
 * @param content        消息正文；工具结果按展示上限截断
 * @param status         消息状态代码
 * @param toolName       工具名；非工具结果为空串
 * @param toolCalls      工具调用列表
 * @param agentName      智能体名称快照；用户输入与平台通知为空串
 * @param modelName      模型名称快照；用户输入与平台通知为空串
 * @param tokenCount     completion token 数；未知为 0
 * @param errorCode      错误码；无错误为 0
 * @param errorMessage   错误信息；无错误为空串
 * @param skillId        技能 ID；非技能工具结果为 0
 * @param skillName      技能名称；非技能工具结果为空串
 * @param skillVersionId 技能版本 ID；非技能工具结果为 0
 * @param skillRevision  技能版本修订号；非技能工具结果为 0
 * @param truncated      工具结果正文是否被截断
 * @param createTime     创建时间，yyyy-MM-dd HH:mm:ss
 */
public record MessageVO(
        Long id,
        String type,
        String noticeType,
        Map<String, Object> noticeData,
        String content,
        String status,
        String toolName,
        List<MessageToolCallVO> toolCalls,
        String agentName,
        String modelName,
        int tokenCount,
        int errorCode,
        String errorMessage,
        Long skillId,
        String skillName,
        Long skillVersionId,
        int skillRevision,
        boolean truncated,
        String createTime) {
}
