package com.dayixia.cache.model;

/**
 * 单个缓存名的覆盖规格，字段为空表示回落全局默认。
 */
public record CacheSpec(Integer maxSize, Long ttlSeconds) {
}
