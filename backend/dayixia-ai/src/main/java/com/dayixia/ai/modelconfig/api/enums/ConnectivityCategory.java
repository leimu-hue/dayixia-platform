package com.dayixia.ai.modelconfig.api.enums;

/**
 * 连通性测试结果分类。
 */
public enum ConnectivityCategory {

    /**
     * 调通。
     */
    SUCCESS,
    /**
     * 鉴权失败（401 / 403）。
     */
    AUTH_FAILED,
    /**
     * 模型不存在（404 或提示模型错误的 400）。
     */
    MODEL_NOT_FOUND,
    /**
     * 超时。
     */
    TIMEOUT,
    /**
     * 网络异常（连接拒绝、DNS 失败等）。
     */
    NETWORK,
    /**
     * 服务端错误（5xx / 429 / 响应不可识别）。
     */
    SERVER_ERROR,
    /**
     * 其他未分类异常。
     */
    UNKNOWN
}
