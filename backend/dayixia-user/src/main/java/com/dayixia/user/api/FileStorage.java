package com.dayixia.user.api;

import com.dayixia.user.api.model.AvatarContent;

/**
 * 文件存储契约（真实扩展点：本地磁盘实现可整体替换为对象存储）。
 *
 * <p>文件名由服务端生成，调用方不传入原始文件名，防路径穿越与恶意文件。
 */
public interface FileStorage {

    /**
     * 保存头像文件。
     *
     * @param originalFilename 上传文件名，仅用于校验允许的图片后缀
     * @param content          文件字节内容
     * @return 头像资源 ID
     * @throws com.dayixia.common.exception.BusinessException 存储写入失败（系统繁忙）
     */
    Long storeAvatar(String originalFilename, byte[] content);

    /**
     * 读取头像文件。
     *
     * @param resourceId 头像资源 ID
     * @return 图片字节内容与登记内容类型
     * @throws com.dayixia.common.exception.BusinessException 资源不存在
     */
    AvatarContent loadAvatar(Long resourceId);

    String contentType(Long resourceId);

    /**
     * 校验头像资源是否属于指定用户。
     *
     * @param resourceId 头像资源 ID
     * @param userId     期望归属的用户 ID
     * @return 资源有效且创建人为该用户时为 true
     */
    boolean isAvatarOwnedBy(Long resourceId, Long userId);

    /**
     * 资料不再引用头像资源时登记异步清理。
     */
    void requestDeleteAvatar(Long resourceId);
}
