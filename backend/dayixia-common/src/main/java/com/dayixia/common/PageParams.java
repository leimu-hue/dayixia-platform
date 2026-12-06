package com.dayixia.common;

/**
 * 分页参数：全平台统一的页码 / 页大小归一化口径。
 *
 * <p>页码小于 1 取 {@link Constants#DEFAULT_PAGE}；页大小缺省 {@link Constants#DEFAULT_PAGE_SIZE}，
 * 并截断到 1–{@link Constants#MAX_PAGE_SIZE}。各模块的分页查询统一走 {@link #normalize(Integer, Integer)}，
 * 不再各自复制一遍归一化逻辑。
 *
 * @param page 归一化后的页码
 * @param size 归一化后的页大小
 */
public record PageParams(int page, int size) {

    /**
     * 归一化页码与页大小。
     *
     * @param page 请求页码，null 或小于 1 取默认值
     * @param size 请求页大小，null 取默认值，超出 1–100 截断
     * @return 归一化后的分页参数
     */
    public static PageParams normalize(Integer page, Integer size) {
        int normalizedPage = page == null || page < 1 ? Constants.DEFAULT_PAGE : page;
        int normalizedSize = size == null ? Constants.DEFAULT_PAGE_SIZE
                : Math.min(Math.max(size, 1), Constants.MAX_PAGE_SIZE);
        return new PageParams(normalizedPage, normalizedSize);
    }
}
