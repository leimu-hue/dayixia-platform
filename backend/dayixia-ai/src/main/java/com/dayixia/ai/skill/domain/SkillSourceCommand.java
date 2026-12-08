package com.dayixia.ai.skill.domain;

import org.springframework.web.multipart.MultipartFile;

/**
 * 取源入参：上传只用 {@code file}，远程只用 {@code url / ref / path}。
 *
 * @param file 上传文件，远程来源为 null
 * @param url  远程地址，上传来源为 null
 * @param ref  分支 / 标签 / 提交，可为 null
 * @param path 包内技能子路径，可为 null
 */
public record SkillSourceCommand(MultipartFile file, String url, String ref, String path) {
}
