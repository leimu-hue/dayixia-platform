package com.dayixia.ai.workspace.api.model;

/**
 * 项目分页查询条件。
 *
 * @param page    页码
 * @param size    页大小
 * @param keyword 名称关键字，最长 64 个码点
 */
public record ProjectPageQuery(Integer page, Integer size, String keyword) {
}
