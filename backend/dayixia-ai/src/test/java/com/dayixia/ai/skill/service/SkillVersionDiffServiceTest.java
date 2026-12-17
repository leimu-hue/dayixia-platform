package com.dayixia.ai.skill.service;

import com.dayixia.ai.skill.entity.AiSkillFile;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证技能版本正文与资源文件的差异计算。
 */
class SkillVersionDiffServiceTest {

    private final SkillVersionDiffService service = new SkillVersionDiffService();

    private static AiSkillFile file(String path, int size, String sha) {
        AiSkillFile file = new AiSkillFile();
        file.setPath(path);
        file.setSize(size);
        file.setSha256(sha);
        return file;
    }

    @Test
    void diffEntry_returnsUnifiedLinesAndNoDiffForEqualContent() {
        var changed = service.diffEntry("one\ntwo", "one\nthree");

        assertThat(changed.changed()).isTrue();
        assertThat(changed.text()).contains(" one", "-two", "+three");
        assertThat(changed.truncated()).isFalse();
        assertThat(service.diffEntry("same", "same").text()).isEmpty();
    }

    @Test
    void diffEntry_truncatesByUtf8ByteLimit() {
        var result = service.diffEntry(("a".repeat(20) + "\n").repeat(3_000),
                ("b".repeat(20) + "\n").repeat(3_000));

        assertThat(result.truncated()).isTrue();
        assertThat(result.text()).contains("diff truncated");
        assertThat(result.text().getBytes(StandardCharsets.UTF_8).length).isLessThan(64 * 1024);
    }

    @Test
    void diffResources_reportsAddedRemovedModifiedInPathOrder() {
        AiSkillFile oldFile = file("b.md", 2, "old");
        AiSkillFile modified = file("a.md", 3, "old");
        AiSkillFile newFile = file("c.md", 4, "new");
        AiSkillFile newModified = file("a.md", 5, "new");

        var changes = service.diffResources(List.of(oldFile, modified), List.of(newFile, newModified));

        assertThat(changes).extracting(change -> change.path() + ":" + change.change())
                .containsExactly("a.md:MODIFIED", "b.md:REMOVED", "c.md:ADDED");
    }
}
