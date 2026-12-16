package com.dayixia.ai.tool.workspace;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 工作区隔离测试（对应测试计划 2.12）：路径越界、非法会话与相对路径解析。
 */
class WorkspaceTest {

    @TempDir
    Path root;

    private WorkspaceResolver resolver;
    private Workspace workspace;

    @BeforeEach
    void setUp() {
        resolver = new WorkspaceResolver(root.toString());
        workspace = resolver.resolve(7L, "session-1");
    }

    @Test
    void resolve_keepsPathInsideSessionRoot() {
        Path resolved = workspace.resolve("notes/todo.md");

        assertThat(resolved).isEqualTo(root.resolve("7").resolve("session-1").resolve("notes").resolve("todo.md"));
        assertThat(workspace.relativize(resolved)).isEqualTo("notes/todo.md");
    }

    @Test
    void resolve_emptyPathIsSessionRoot() {
        assertThat(workspace.resolve("")).isEqualTo(workspace.root());
    }

    @Test
    void resolve_rejectsCurrentDirectorySegment() {
        assertThatThrownBy(() -> workspace.resolve("."))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_WORKSPACE_PATH_INVALID));
    }

    @Test
    void resolve_rejectsTraversalAndAbsolutePaths() {
        assertThatThrownBy(() -> workspace.resolve("../escape.md"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_WORKSPACE_PATH_INVALID));
        assertThatThrownBy(() -> workspace.resolve("/etc/passwd"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_WORKSPACE_PATH_INVALID));
        assertThatThrownBy(() -> workspace.resolve("a\\b.md"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_WORKSPACE_PATH_INVALID));
        assertThatThrownBy(() -> workspace.resolve("C:/secret.md"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_WORKSPACE_PATH_INVALID));
        assertThatThrownBy(() -> workspace.resolve("a//b.md"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_WORKSPACE_PATH_INVALID));
    }

    @Test
    void resolve_rejectsInvalidUserAndSession() {
        assertThatThrownBy(() -> resolver.resolve(0L, "session-1"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_WORKSPACE_PATH_INVALID));
        assertThatThrownBy(() -> resolver.resolve(7L, "../session"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_WORKSPACE_PATH_INVALID));
        assertThatThrownBy(() -> resolver.resolve(null, "session-1"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_WORKSPACE_PATH_INVALID));
    }

    @Test
    void resolve_isStableAcrossSameUserAndSession() {
        Workspace same = resolver.resolve(7L, "session-1");

        assertThat(same.root()).isEqualTo(workspace.root());
    }

    @Test
    void isSafe_rejectsSiblingSessionPath() throws Exception {
        Path sibling = root.resolve("8").resolve("session-2");
        java.nio.file.Files.createDirectories(sibling);
        Path siblingFile = sibling.resolve("secret.md");
        java.nio.file.Files.writeString(siblingFile, "secret");

        assertThat(workspace.isSafe(siblingFile)).isFalse();
    }

    @Test
    void resolve_acceptsPathInsideSessionRootAfterDirectoryCreated() throws Exception {
        Path resolved = workspace.resolve("notes/todo.md");
        java.nio.file.Files.createDirectories(resolved.getParent());

        assertThat(workspace.resolve("notes/todo.md")).isEqualTo(resolved);
        assertThat(workspace.isSafe(resolved)).isTrue();
    }
}
