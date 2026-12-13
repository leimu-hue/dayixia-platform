package com.dayixia.ai.skill.importer;

import com.dayixia.ai.skill.api.enums.SkillCandidateStatus;
import com.dayixia.ai.skill.config.SkillImportProperties;
import com.dayixia.ai.skill.importer.model.SkillAnchor;
import com.dayixia.ai.skill.importer.model.SkillAnchorIndex;
import com.dayixia.ai.skill.support.SkillMetadataCodec;
import com.dayixia.ai.support.ExtParamsCodec;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.fileresource.api.ResourceStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 锚点扫描测试（对应测试计划 2.3）：剥包装目录、扫描根裁剪、祖先收敛、双路径与提示项。
 *
 * <p>锚点 {@code SKILL.md} 是候选的唯一来源；扫描只读条目名与锚点内容，不读其余条目。
 */
class SkillAnchorScannerTest {

    private static final SkillImportProperties PROPERTIES = new SkillImportProperties(
            null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);

    private static final Long PACKAGE_REF = 17L;
    private ResourceStore resourceStore;
    private SkillAnchorScanner scanner;
    private byte[] packageBytes;

    private static SkillAnchorScanner scanner(SkillImportProperties properties, ResourceStore store) {
        return new SkillAnchorScanner(properties,
                new SkillFrontmatterParser(properties,
                        new SkillMetadataCodec(new ExtParamsCodec(new ObjectMapper()))), store);
    }

    private static String skillMd(String name) {
        return "---\nname: " + name + "\ndescription: 生成后台管理页面\n---\n\n# 指令\n\n内容\n";
    }

    private static List<String> rootPaths(SkillAnchorIndex index) {
        return index.anchors().stream().map(SkillAnchor::rootPath).toList();
    }

    private static List<String> warningCodes(SkillAnchorIndex index) {
        return index.warnings().stream().map(warning -> warning.code()).toList();
    }

    private static void put(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(UTF_8));
        zip.closeEntry();
    }

    @BeforeEach
    void setUp() {
        resourceStore = mock(ResourceStore.class);
        scanner = scanner(PROPERTIES, resourceStore);
        when(resourceStore.openRead(any(Long.class)))
                .thenAnswer(ignored -> new ByteArrayInputStream(packageBytes));
    }

    private Long archive(String... pathsAndContents) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(output, UTF_8)) {
            for (int index = 0; index < pathsAndContents.length; index += 2) {
                put(zip, pathsAndContents[index], pathsAndContents[index + 1]);
            }
        }
        return register(output.toByteArray());
    }

    /**
     * 多技能仓库包：单层包装目录 + 多个技能目录，条目总数超过旧的 2 倍 maxFiles 口径。
     */
    private Long repositoryArchive(int skills, int filesPerSkill) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(output, UTF_8)) {
            put(zip, "repo-5a37a63/", "");
            for (int skill = 0; skill < skills; skill++) {
                String root = "repo-5a37a63/skills/skill-" + skill;
                put(zip, root + "/", "");
                put(zip, root + "/SKILL.md", skillMd("skill-" + skill));
                for (int index = 0; index < filesPerSkill; index++) {
                    put(zip, root + "/references/doc-" + index + ".md", "# 文档\n");
                    put(zip, root + "/scripts/run-" + index + ".mjs", "export {};\n");
                }
            }
        }
        return register(output.toByteArray());
    }

    private Long flatArchive(int fileEntries) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(output, UTF_8)) {
            for (int index = 0; index < fileEntries; index++) {
                put(zip, "doc-" + index + ".md", "x");
            }
        }
        return register(output.toByteArray());
    }

    private Long markdown(String content) {
        return register(content.getBytes(UTF_8));
    }

    private Long register(byte[] content) {
        packageBytes = content;
        return PACKAGE_REF;
    }

    @Test
    void scan_rootAnchorMakesWholePackageSingleSkill() throws IOException {
        Long archive = archive("SKILL.md", skillMd("admin-page-builder"), "references/table.md", "# 表格\n");

        SkillAnchorIndex index = scanner.scan(archive, "");

        assertThat(index.rootAnchor()).isTrue();
        assertThat(index.wrapperPrefix()).isEmpty();
        assertThat(rootPaths(index)).containsExactly("");
        assertThat(index.anchors().get(0).sourcePath()).isEmpty();
        assertThat(index.anchors().get(0).name()).isEqualTo("admin-page-builder");
        assertThat(index.anchors().get(0).fileCount()).isEqualTo(1);
        assertThat(index.anchors().get(0).status()).isEqualTo(SkillCandidateStatus.READY);
    }

    @Test
    void scan_singleSkillDirectoryIsNotStrippedAsWrapper() throws IOException {
        Long archive = archive("admin-page-builder/SKILL.md", skillMd("admin-page-builder"),
                "admin-page-builder/references/table.md", "# 表格\n");

        SkillAnchorIndex index = scanner.scan(archive, "");

        assertThat(index.rootAnchor()).isFalse();
        assertThat(index.wrapperPrefix()).isEmpty();
        assertThat(rootPaths(index)).containsExactly("admin-page-builder");
        assertThat(index.anchors().get(0).sourcePath()).isEqualTo("admin-page-builder");
    }

    /**
     * Windows 自带压缩可能把条目分隔符写成反斜杠；扫描阶段应先归一化再识别技能根。
     */
    @Test
    void scan_windowsSeparatorEntriesAreNormalized() throws IOException {
        Long archive = archive("admin-page-builder\\SKILL.md", skillMd("admin-page-builder"),
                "admin-page-builder\\references\\table.md", "# 表格\n");

        SkillAnchorIndex index = scanner.scan(archive, "");

        assertThat(rootPaths(index)).containsExactly("admin-page-builder");
        assertThat(index.anchors().get(0).fileCount()).isEqualTo(1);
    }

    @Test
    void scan_githubZipballStripsTopLevelShaSegment() throws IOException {
        Long archive = archive(
                "vercel-labs-agent-skills-5a37a63/skills/vercel-optimize/SKILL.md", skillMd("vercel-optimize"),
                "vercel-labs-agent-skills-5a37a63/skills/web-design/SKILL.md", skillMd("web-design"),
                "vercel-labs-agent-skills-5a37a63/packages/tests/README.md", "# fixture\n");

        SkillAnchorIndex index = scanner.scan(archive, "");

        assertThat(index.wrapperPrefix()).isEqualTo("vercel-labs-agent-skills-5a37a63/");
        assertThat(rootPaths(index)).containsExactly("skills/vercel-optimize", "skills/web-design");
        assertThat(index.anchors()).extracting(SkillAnchor::sourcePath)
                .containsExactly("skills/vercel-optimize", "skills/web-design");
    }

    @Test
    void scan_scanRootCropsBeforeNamingCandidatesAndKeepsSourcePath() throws IOException {
        Long archive = archive(
                "repo-sha/skills/vercel-optimize/SKILL.md", skillMd("vercel-optimize"),
                "repo-sha/skills/web-design/SKILL.md", skillMd("web-design"),
                "repo-sha/other/SKILL.md", skillMd("other"));

        SkillAnchorIndex index = scanner.scan(archive, "skills");

        assertThat(rootPaths(index)).containsExactly("vercel-optimize", "web-design");
        assertThat(index.anchors()).extracting(SkillAnchor::sourcePath)
                .containsExactly("skills/vercel-optimize", "skills/web-design");
    }

    @Test
    void scan_nestedAnchorsCollapseIntoAncestorWithWarning() throws IOException {
        // 第二个首段不同的条目用于阻止单层包装剥离，确保技能根保持完整路径
        Long archive = archive(
                "skills/parent/SKILL.md", skillMd("parent"),
                "skills/parent/nested/SKILL.md", skillMd("nested"),
                "docs/README.md", "# 说明\n");

        SkillAnchorIndex index = scanner.scan(archive, "");

        assertThat(rootPaths(index)).containsExactly("skills/parent");
        assertThat(index.anchors().get(0).warnings()).extracting(warning -> warning.code())
                .contains("NESTED_SKILL");
    }

    @Test
    void scan_unparsableAnchorBecomesInvalidCandidate() throws IOException {
        Long archive = archive("broken/SKILL.md", "# 缺少 frontmatter\n", "broken/a.md", "x\n");

        SkillAnchorIndex index = scanner.scan(archive, "");

        assertThat(rootPaths(index)).containsExactly("broken");
        assertThat(index.anchors().get(0).status()).isEqualTo(SkillCandidateStatus.INVALID);
        assertThat(index.anchors().get(0).name()).isEmpty();
        assertThat(index.anchors().get(0).message()).isNotBlank();
    }

    @Test
    void scan_noAnchorYieldsNoCandidateAndWarning() throws IOException {
        Long archive = archive("docs/readme.md", "# 说明\n");

        SkillAnchorIndex index = scanner.scan(archive, "");

        assertThat(index.anchors()).isEmpty();
        assertThat(warningCodes(index)).contains("MISSING_ANCHOR");
    }

    @Test
    void scan_emptyScanRootIsWarned() throws IOException {
        Long archive = archive("skills/a/SKILL.md", skillMd("a"));

        SkillAnchorIndex index = scanner.scan(archive, "missing-root");

        assertThat(index.anchors()).isEmpty();
        assertThat(warningCodes(index)).contains("SCAN_ROOT_EMPTY");
    }

    @Test
    void scan_systemFilesAreIgnoredAndCounted() throws IOException {
        Long archive = archive("skills/a/SKILL.md", skillMd("a"), "skills/a/.DS_Store", "junk");

        SkillAnchorIndex index = scanner.scan(archive, "");

        assertThat(warningCodes(index)).contains("IGNORED_SYSTEM_FILE");
        assertThat(index.anchors().get(0).fileCount()).isZero();
    }

    @Test
    void scan_directoryNameMismatchIsPerCandidateWarning() throws IOException {
        Long archive = archive("skills/wrapped/SKILL.md", skillMd("admin-page-builder"));

        SkillAnchorIndex index = scanner.scan(archive, "");

        assertThat(index.anchors().get(0).warnings()).extracting(warning -> warning.code())
                .contains("NAME_DIR_MISMATCH");
    }

    @Test
    void scan_singleMarkdownFileIsOneRootCandidate() throws IOException {
        Long archive = markdown(skillMd("admin-page-builder"));

        SkillAnchorIndex index = scanner.scan(archive, "");

        assertThat(index.rootAnchor()).isTrue();
        assertThat(rootPaths(index)).containsExactly("");
        assertThat(index.anchors().get(0).name()).isEqualTo("admin-page-builder");
        assertThat(index.anchors().get(0).fileCount()).isZero();
    }

    @Test
    void scan_repositoryPackageWithManyEntriesIsNotRejectedByEntryCount() throws IOException {
        // 480 条的仓库包真实存在：整包条目数是各技能之和，不能按单个技能的 maxFiles 折算拒绝
        Long archive = repositoryArchive(9, 40);

        SkillAnchorIndex index = scanner.scan(archive, "");

        assertThat(index.wrapperPrefix()).isEqualTo("repo-5a37a63/");
        assertThat(rootPaths(index)).hasSize(9);
        assertThat(index.anchors()).allSatisfy(anchor -> {
            assertThat(anchor.status()).isEqualTo(SkillCandidateStatus.READY);
            // .mjs 不在白名单内，只计保留的 .md
            assertThat(anchor.fileCount()).isEqualTo(40);
        });
    }

    @Test
    void scan_rejectsArchiveOverEntryLimit() throws IOException {
        Long archive = flatArchive(SkillArchive.MAX_ARCHIVE_ENTRIES + 1);

        assertThatThrownBy(() -> scanner.scan(archive, ""))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> {
                    BusinessException business = (BusinessException) thrown;
                    assertThat(business.getErrorCode()).isEqualTo(ErrorCode.SKILL_PACKAGE_INVALID);
                    assertThat(String.valueOf(business.getArgs()[0])).contains("entries");
                });
    }
}
