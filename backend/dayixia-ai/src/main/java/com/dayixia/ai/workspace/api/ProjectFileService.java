package com.dayixia.ai.workspace.api;

import com.dayixia.ai.workspace.api.model.FileNode;
import com.dayixia.ai.workspace.api.model.RawFileContent;
import com.dayixia.ai.workspace.api.model.TextPreview;

import java.util.List;

/**
 * 项目文件只读浏览与目录大小校验契约。
 */
public interface ProjectFileService {

    /**
     * 列出项目目录直接子项，按目录优先、名称升序排列。
     *
     * @param ownerUserId 项目属主用户 ID
     * @param projectId   项目 ID
     * @param path        相对项目根的目录路径，空白表示项目根
     * @return 直接子项列表
     */
    List<FileNode> list(Long ownerUserId, Long projectId, String path);

    /**
     * 读取项目内受支持扩展名的文本文件预览。
     *
     * @param ownerUserId 项目属主用户 ID
     * @param projectId   项目 ID
     * @param path        相对项目根的文件路径
     * @return 文本预览结果
     */
    TextPreview readText(Long ownerUserId, Long projectId, String path);

    /**
     * 打开项目内受支持扩展名的图片原始文件流。
     *
     * @param ownerUserId 项目属主用户 ID
     * @param projectId   项目 ID
     * @param path        相对项目根的文件路径
     * @return 原始文件流与媒体类型
     */
    RawFileContent readRaw(Long ownerUserId, Long projectId, String path);

    /**
     * 校验项目目录累计大小不超过配额。
     *
     * @param ownerUserId 项目属主用户 ID
     * @param projectId   项目 ID
     */
    void assertWithinLimit(Long ownerUserId, Long projectId);
}
