package com.dayixia.ai.workspace.web;

import com.dayixia.ai.workspace.api.ProjectFileService;
import com.dayixia.ai.workspace.api.model.FileNode;
import com.dayixia.ai.workspace.api.model.RawFileContent;
import com.dayixia.ai.workspace.api.model.TextPreview;
import com.dayixia.common.Result;
import com.dayixia.common.annotation.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 用户侧项目文件只读浏览控制器。
 */
@RestController
@RequestMapping("/api/projects/{id}/files")
@RequiredArgsConstructor
public class ProjectFileController {

    private final ProjectFileService projectFileService;

    /**
     * 列出项目目录直接子项。
     */
    @GetMapping
    public Result<List<FileNode>> list(@CurrentUser Long userId,
                                       @PathVariable("id") Long projectId,
                                       @RequestParam(value = "path", required = false) String path) {
        return Result.ok(projectFileService.list(userId, projectId, path == null ? "" : path));
    }

    /**
     * 读取项目文本文件预览。
     */
    @GetMapping("/content")
    public Result<TextPreview> content(@CurrentUser Long userId,
                                       @PathVariable("id") Long projectId,
                                       @RequestParam("path") String path) {
        return Result.ok(projectFileService.readText(userId, projectId, path));
    }

    /**
     * 读取项目图片原始文件流。
     */
    @GetMapping("/raw")
    public ResponseEntity<InputStreamResource> raw(@CurrentUser Long userId,
                                                   @PathVariable("id") Long projectId,
                                                   @RequestParam("path") String path) {
        RawFileContent raw = projectFileService.readRaw(userId, projectId, path);
        MediaType mediaType = MediaType.parseMediaType(raw.contentType());
        return ResponseEntity.status(HttpStatus.OK)
                .contentType(mediaType)
                .body(new InputStreamResource(raw.stream()));
    }
}
