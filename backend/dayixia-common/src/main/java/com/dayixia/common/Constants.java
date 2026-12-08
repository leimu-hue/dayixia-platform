package com.dayixia.common;

/**
 * 跨模块共用的全局常量。
 *
 * <p>收录标准：两个及以上模块使用、且属于平台级约定。只在单个模块内部使用的常量留在使用处，
 * 不往这里堆——常量离开上下文后名字容易失真，也会让 common 变成杂物间。
 */
public final class Constants {

    /**
     * 默认页码。
     */
    public static final int DEFAULT_PAGE = 1;

    /**
     * 默认页大小。
     */
    public static final int DEFAULT_PAGE_SIZE = 10;

    /**
     * 页大小上限。
     */
    public static final int MAX_PAGE_SIZE = 100;

    private Constants() {
    }
}
