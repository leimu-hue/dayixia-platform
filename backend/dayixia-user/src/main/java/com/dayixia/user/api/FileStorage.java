package com.dayixia.user.api;

/**
 * 文件存储契约（真实扩展点：本地磁盘实现可整体替换为对象存储）。
 *
 * <p>文件名由服务端生成，调用方不传入原始文件名，防路径穿越与恶意文件。
 */
public interface FileStorage {

    /**
     * 保存头像文件。
     *
     * @param suffix  文件后缀（jpg / jpeg / png / webp）
     * @param content 文件字节内容
     * @return 可访问 URL（形如 /api/files/avatars/{生成文件名}）
     * @throws com.dayixia.common.exception.BusinessException 存储写入失败（系统繁忙）
     */
    String storeAvatar(String suffix, byte[] content);

    /**
     * 读取头像文件。
     *
     * @param filename 上传接口返回 URL 的末段文件名
     * @return 图片字节内容
     * @throws com.dayixia.common.exception.BusinessException 文件名非法或文件缺失（文件不存在）
     */
    byte[] loadAvatar(String filename);

    /**
     * 资料不再引用平台头像时登记异步清理；外部头像 URL 不执行清理。
     */
    void requestDeleteAvatar(String avatarUrl);
}
