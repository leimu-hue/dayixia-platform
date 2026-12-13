package com.dayixia.ai.skill.importer;

import com.dayixia.ai.skill.config.SkillImportProperties;
import com.dayixia.ai.skill.domain.SkillPackage;
import com.dayixia.ai.skill.support.SkillMetadataCodec;
import com.dayixia.ai.support.ExtParamsCodec;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.fileresource.api.ResourceStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;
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
 * 技能包选择性物化行为测试（对应测试计划 2.1、2.4）。
 *
 * <p>来源在准备阶段已保存为资源，本类只验证按技能根读取：剥单层包装目录、按扫描根裁剪、
 * 说明文件解析与资源白名单/大小/层级/大小写校验。
 */
class SkillPackageReaderTest {

    private static final SkillImportProperties PROPERTIES = new SkillImportProperties(
            null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);

    private static final Long PACKAGE_REF = 17L;
    private ResourceStore resourceStore;
    private SkillPackageReader reader;
    private byte[] packageBytes;

    private static SkillPackageReader reader(SkillImportProperties properties, ResourceStore store) {
        return new SkillPackageReader(properties,
                new SkillFrontmatterParser(properties,
                        new SkillMetadataCodec(new ExtParamsCodec(new ObjectMapper()))), store);
    }

    private static String skillMd(String name) {
        return "---\nname: " + name + "\ndescription: 生成后台管理页面\n---\n\n# 指令\n\n内容\n";
    }

    @BeforeEach
    void setUp() {
        resourceStore = mock(ResourceStore.class);
        reader = reader(PROPERTIES, resourceStore);
    }

    /**
     * 单文件上限调小，避免测试构造 1 MB 正文。
     */
    private SkillPackageReader readerWithSmallFileLimit(DataSize maxFileSize) {
        SkillImportProperties properties = new SkillImportProperties(
                null, null, maxFileSize, null, null, null, null, null, null, null, null, null, null, null, null,
                null, null);
        return reader(properties, resourceStore);
    }

    private Long archive(String... pathsAndContents) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(output, UTF_8)) {
            for (int index = 0; index < pathsAndContents.length; index += 2) {
                zip.putNextEntry(new ZipEntry(pathsAndContents[index]));
                zip.write(pathsAndContents[index + 1].getBytes(UTF_8));
                zip.closeEntry();
            }
        }
        return register(output.toByteArray());
    }

    private Long markdown(String content) {
        return register(content.getBytes(UTF_8));
    }

    private Long register(byte[] content) {
        packageBytes = content;
        when(resourceStore.openRead(PACKAGE_REF))
                .thenAnswer(ignored -> new ByteArrayInputStream(content));
        return PACKAGE_REF;
    }

    @Test
    void read_directoryPackageCollectsResourcesRelativeToRoot() throws IOException {
        Long archive = archive("admin-page-builder/SKILL.md", skillMd("admin-page-builder"),
                "admin-page-builder/references/table.md", "# 表格\n");

        SkillPackage pkg = reader.read(archive, "admin-page-builder");

        assertThat(pkg.frontmatter().name()).isEqualTo("admin-page-builder");
        assertThat(pkg.content()).startsWith("# 指令");
        assertThat(pkg.files()).extracting("path").containsExactly("references/table.md");
        assertThat(pkg.warnings()).isEmpty();
    }

    @Test
    void read_utf8CsvResourceIsKeptAsText() throws IOException {
        String csv = "名称,数量\n中文,3\n";
        Long archive = archive("admin-page-builder/SKILL.md", skillMd("admin-page-builder"),
                "admin-page-builder/data/table.csv", csv);

        SkillPackage pkg = reader.read(archive, "admin-page-builder");

        assertThat(pkg.files()).extracting("path").containsExactly("data/table.csv");
        assertThat(pkg.files().get(0).content()).isEqualTo(csv);
        assertThat(pkg.files().get(0).size()).isEqualTo(csv.getBytes(UTF_8).length);
        assertThat(pkg.warnings()).isEmpty();
    }

    @Test
    void read_multiSkillWithoutRootIsAmbiguous() throws IOException {
        Long archive = archive("skill-a/SKILL.md", skillMd("skill-a"),
                "skill-b/SKILL.md", skillMd("skill-b"));

        assertThatThrownBy(() -> reader.read(archive, ""))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.SKILL_PACKAGE_AMBIGUOUS));
    }

    @Test
    void read_multiSkillWithRootLocatesSingleSkill() throws IOException {
        Long archive = archive("skill-a/SKILL.md", skillMd("skill-a"),
                "skill-b/SKILL.md", skillMd("skill-b"));

        SkillPackage pkg = reader.read(archive, "skill-b");

        assertThat(pkg.frontmatter().name()).isEqualTo("skill-b");
    }

    @Test
    void read_unknownRootIsAmbiguous() throws IOException {
        Long archive = archive("skill-a/SKILL.md", skillMd("skill-a"));

        assertThatThrownBy(() -> reader.read(archive, "missing"))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.SKILL_PACKAGE_AMBIGUOUS));
    }

    @Test
    void read_rejectsPathTraversalEntry() throws IOException {
        Long archive = archive("skill-a/SKILL.md", skillMd("skill-a"), "../evil.md", "x");

        assertThatThrownBy(() -> reader.read(archive, "skill-a"))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.SKILL_PACKAGE_INVALID));
    }

    /**
     * 反斜杠先归一化再校验，不能成为绕过目录穿越检查的入口。
     */
    @Test
    void read_rejectsWindowsSeparatorPathTraversal() throws IOException {
        Long archive = archive("skill-a\\SKILL.md", skillMd("skill-a"), "..\\evil.md", "x");

        assertThatThrownBy(() -> reader.read(archive, "skill-a"))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.SKILL_PACKAGE_INVALID));
    }

    @Test
    void read_skipsUnsupportedFileWithWarning() throws IOException {
        Long archive = archive("skill-a/SKILL.md", skillMd("skill-a"), "skill-a/assets/logo.png", "binary");

        SkillPackage pkg = reader.read(archive, "skill-a");

        assertThat(pkg.files()).isEmpty();
        assertThat(pkg.warnings()).extracting("code").containsExactly("SKIPPED_FILE");
    }

    @Test
    void read_rejectsCaseOnlyDuplicatePath() throws IOException {
        Long archive = archive("skill-a/SKILL.md", skillMd("skill-a"),
                "skill-a/a.md", "x",
                "skill-a/A.md", "y");

        assertThatThrownBy(() -> reader.read(archive, "skill-a"))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> {
                    BusinessException business = (BusinessException) thrown;
                    assertThat(business.getErrorCode()).isEqualTo(ErrorCode.SKILL_PACKAGE_INVALID);
                    assertThat(String.valueOf(business.getArgs()[0])).contains("duplicate path");
                });
    }

    @Test
    void read_singleMarkdownFileYieldsNoResources() throws IOException {
        Long archive = markdown(skillMd("admin-page-builder"));

        SkillPackage pkg = reader.read(archive, "");

        assertThat(pkg.frontmatter().name()).isEqualTo("admin-page-builder");
        assertThat(pkg.files()).isEmpty();
    }

    @Test
    void read_singleMarkdownFileWithRootIsAmbiguous() throws IOException {
        Long archive = markdown(skillMd("admin-page-builder"));

        assertThatThrownBy(() -> reader.read(archive, "skills/foo"))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.SKILL_PACKAGE_AMBIGUOUS));
    }

    @Test
    void read_warnsWhenDirectoryNameDiffersFromFrontmatterName() throws IOException {
        Long archive = archive("wrapped-skill/SKILL.md", skillMd("admin-page-builder"));

        SkillPackage pkg = reader.read(archive, "wrapped-skill");

        assertThat(pkg.warnings()).extracting("code").contains("NAME_DIR_MISMATCH");
    }

    @Test
    void read_githubZipballStripsWrapperBeforeScopingRoot() throws IOException {
        Long archive = archive(
                "vercel-labs-agent-skills-5a37a63/skills/vercel-optimize/SKILL.md",
                skillMd("vercel-optimize"),
                "vercel-labs-agent-skills-5a37a63/skills/vercel-optimize/references/api.md", "# API\n",
                "vercel-labs-agent-skills-5a37a63/packages/tests/fixtures/README.md", "# fixture\n");

        SkillPackage pkg = reader.read(archive, "skills/vercel-optimize");

        assertThat(pkg.frontmatter().name()).isEqualTo("vercel-optimize");
        assertThat(pkg.files()).extracting("path").containsExactly("references/api.md");
    }

    @Test
    void read_ignoresDeepDirectoryEntries() throws IOException {
        Long archive = archive(
                "repo-sha/skills/foo/SKILL.md", skillMd("foo"),
                "repo-sha/packages/a/b/c/d/e/f/", "");

        SkillPackage pkg = reader.read(archive, "skills/foo");

        assertThat(pkg.frontmatter().name()).isEqualTo("foo");
        assertThat(pkg.files()).isEmpty();
    }

    @Test
    void read_rejectsSkillResourceExceedingConfiguredDepth() throws IOException {
        Long archive = archive(
                "repo-sha/skills/foo/SKILL.md", skillMd("foo"),
                "repo-sha/skills/foo/a/b/c/d/e/f.md", "# deep\n");

        assertThatThrownBy(() -> reader.read(archive, "skills/foo"))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getArgs()[0].toString())
                        .contains("path depth"));
    }

    @Test
    void read_rejectsOversizedSkillResource() throws IOException {
        Long archive = archive(
                "repo-sha/skills/foo/SKILL.md", skillMd("foo"),
                "repo-sha/skills/foo/references/metrics.json", "x".repeat(200));

        assertThatThrownBy(() -> readerWithSmallFileLimit(DataSize.ofBytes(100))
                .read(archive, "skills/foo"))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.FILE_SIZE_EXCEEDED));
    }

    @Test
    void read_customTextExtensionsTakeEffect() throws IOException {
        Long archive = archive(
                "repo-sha/skills/foo/SKILL.md", skillMd("foo"),
                "repo-sha/skills/foo/data.bin", "text\n",
                "repo-sha/skills/foo/notes.json", "{}\n");

        SkillImportProperties properties = new SkillImportProperties(null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, List.of("bin"), null, null);
        ResourceStore customStore = mock(ResourceStore.class);
        when(customStore.openRead(any(Long.class)))
                .thenAnswer(ignored -> new ByteArrayInputStream(packageBytes));
        SkillPackage pkg = reader(properties, customStore).read(archive, "skills/foo");

        assertThat(pkg.frontmatter().name()).isEqualTo("foo");
        assertThat(pkg.files()).extracting("path").containsExactly("data.bin");
        assertThat(pkg.warnings()).extracting("code").contains("SKIPPED_FILE");
    }

}
