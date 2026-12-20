package com.dayixia.ai.tool.sandbox;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 沙箱隔离测试：路径越界、非法项目与相对路径解析。
 */
class SandboxTest {

    @TempDir
    Path root;

    private SandboxResolver resolver;
    private Sandbox sandbox;

    @BeforeEach
    void setUp() {
        resolver = new SandboxResolver(root.toString());
        sandbox = resolver.resolve(7L, 11L);
    }

    @Test
    void resolve_keepsPathInsideProjectRoot() {
        Path resolved = sandbox.resolve("notes/todo.md");

        assertThat(resolved).isEqualTo(root.resolve("7").resolve("11").resolve("notes").resolve("todo.md"));
        assertThat(sandbox.relativize(resolved)).isEqualTo("notes/todo.md");
    }

    @Test
    void resolve_emptyPathIsProjectRoot() {
        assertThat(sandbox.resolve("")).isEqualTo(sandbox.root());
    }

    @Test
    void resolve_rejectsCurrentDirectorySegment() {
        assertThatThrownBy(() -> sandbox.resolve("."))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_WORKSPACE_PATH_INVALID));
    }

    @Test
    void resolve_rejectsTraversalAndAbsolutePaths() {
        assertThatThrownBy(() -> sandbox.resolve("../escape.md"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_WORKSPACE_PATH_INVALID));
        assertThatThrownBy(() -> sandbox.resolve("/etc/passwd"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_WORKSPACE_PATH_INVALID));
        assertThatThrownBy(() -> sandbox.resolve("a\\b.md"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_WORKSPACE_PATH_INVALID));
        assertThatThrownBy(() -> sandbox.resolve("C:/secret.md"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_WORKSPACE_PATH_INVALID));
        assertThatThrownBy(() -> sandbox.resolve("a//b.md"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_WORKSPACE_PATH_INVALID));
    }

    @Test
    void resolve_rejectsInvalidUserAndProject() {
        assertThatThrownBy(() -> resolver.resolve(0L, 11L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_WORKSPACE_PATH_INVALID));
        assertThatThrownBy(() -> resolver.resolve(7L, 0L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_WORKSPACE_PATH_INVALID));
        assertThatThrownBy(() -> resolver.resolve(null, 11L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_WORKSPACE_PATH_INVALID));
        assertThatThrownBy(() -> resolver.resolve(7L, null))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_WORKSPACE_PATH_INVALID));
    }

    @Test
    void resolve_isStableAcrossSameUserAndProject() {
        Sandbox same = resolver.resolve(7L, 11L);

        assertThat(same.root()).isEqualTo(sandbox.root());
    }

    @Test
    void isSafe_rejectsSiblingProjectPath() throws Exception {
        Path sibling = root.resolve("8").resolve("12");
        Files.createDirectories(sibling);
        Path siblingFile = sibling.resolve("secret.md");
        Files.writeString(siblingFile, "secret");

        assertThat(sandbox.isSafe(siblingFile)).isFalse();
    }

    @Test
    void resolve_acceptsPathInsideProjectRootAfterDirectoryCreated() throws Exception {
        Path resolved = sandbox.resolve("notes/todo.md");
        Files.createDirectories(resolved.getParent());

        assertThat(sandbox.resolve("notes/todo.md")).isEqualTo(resolved);
        assertThat(sandbox.isSafe(resolved)).isTrue();
    }
}
