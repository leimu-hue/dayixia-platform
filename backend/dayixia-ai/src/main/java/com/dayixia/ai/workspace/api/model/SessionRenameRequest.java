package com.dayixia.ai.workspace.api.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 修改会话标题请求体。
 *
 * @param title 新标题
 */
public record SessionRenameRequest(
        @NotBlank @Size(max = 100) String title) {

    public SessionRenameRequest {
        title = title == null ? null : title.trim();
    }
}
