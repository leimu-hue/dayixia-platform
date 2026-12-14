package com.dayixia.ai.agent.api.model;

/**
 * 智能体分页查询条件。
 *
 * <p>分页参数越界不在本对象内纠正，由 AgentService 统一走 {@code PageParams.normalize}。
 *
 * @param page    页码
 * @param size    页大小
 * @param keyword 名称或描述关键字
 * @param status  状态库值：0-停用，1-启用
 */
public record AgentPageQuery(Integer page, Integer size, String keyword, Integer status) {
}
