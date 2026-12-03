package com.dayixia.common;

import java.util.List;

/**
 * 分页结构。
 *
 * @param total 总条数
 * @param page  当前页码
 * @param size  当前页大小
 * @param list  当前页数据
 */
public record PageResult<T>(long total, int page, int size, List<T> list) {
}
