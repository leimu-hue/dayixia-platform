package com.dayixia.ai.skill.importer;

import com.dayixia.ai.modelconfig.support.ExtParamsCodec;
import com.dayixia.ai.skill.config.SkillImportProperties;
import com.dayixia.ai.skill.domain.SkillPackage;
import com.dayixia.ai.skill.importer.exception.SkillPathRequiredException;
import com.dayixia.ai.skill.support.SkillMetadataCodec;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 技能包读取与定位行为测试（对应测试计划 2.1、2.4）。
 */
class SkillPackageReaderTest {

    private static final SkillImportProperties PROPERTIES = new SkillImportProperties(
            null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);

    private final SkillPackageReader reader = new SkillPackageReader(PROPERTIES,
            new SkillFrontmatterParser(PROPERTIES,
                    new SkillMetadataCodec(new ExtParamsCodec(new ObjectMapper()))));

    /** 单文件上限调小，避免测试构造 1 MB 正文。 */
    private static SkillPackageReader readerWithSmallFileLimit(DataSize maxFileSize) {
        SkillImportProperties properties = new SkillImportProperties(
                null, null, maxFileSize, null, null, null, null, null, null, null, null, null, null, null, null);
        return new SkillPackageReader(properties,
                new SkillFrontmatterParser(properties,
                        new SkillMetadataCodec(new ExtParamsCodec(new ObjectMapper()))));
    }

    private static String skillMd(String name) {
        return "---\nname: " + name + "\ndescription: 生成后台管理页面\n---\n\n# 指令\n\n内容\n";
    }

    private static byte[] zip(String... pathsAndContents) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (int index = 0; index < pathsAndContents.length; index += 2) {
                zip.putNextEntry(new ZipEntry(pathsAndContents[index]));
                zip.write(pathsAndContents[index + 1].getBytes(UTF_8));
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }

    @Test
    void read_directoryPackageCollectsResourcesRelativeToRoot() throws IOException {
        byte[] zip = zip("admin-page-builder/SKILL.md", skillMd("admin-page-builder"),
                "admin-page-builder/references/table.md", "# 表格\n");

        SkillPackage pkg = reader.read(zip, "admin-page-builder.zip", "");

        assertThat(pkg.frontmatter().name()).isEqualTo("admin-page-builder");
        assertThat(pkg.content()).startsWith("# 指令");
        assertThat(pkg.files()).extracting("path").containsExactly("references/table.md");
        assertThat(pkg.warnings()).isEmpty();
    }

    @Test
    void read_utf8CsvResourceIsKeptAsText() throws IOException {
        String csv = "名称,数量\n中文,3\n";
        byte[] zip = zip("admin-page-builder/SKILL.md", skillMd("admin-page-builder"),
                "admin-page-builder/data/table.csv", csv);

        SkillPackage pkg = reader.read(zip, "admin-page-builder.zip", "");

        assertThat(pkg.files()).extracting("path").containsExactly("data/table.csv");
        assertThat(pkg.files().get(0).content()).isEqualTo(csv);
        assertThat(pkg.files().get(0).size()).isEqualTo(csv.getBytes(UTF_8).length);
        assertThat(pkg.warnings()).isEmpty();
    }

    @Test
    void read_multiSkillWithoutPathThrowsPathRequiredWithCandidates() throws IOException {
        byte[] zip = zip("repo-sha/skill-a/SKILL.md", skillMd("skill-a"),
                "repo-sha/skill-b/SKILL.md", skillMd("skill-b"));

        assertThatThrownBy(() -> reader.read(zip, "repo.zip", ""))
                .isInstanceOf(SkillPathRequiredException.class)
                .satisfies(thrown -> {
                    SkillPathRequiredException required = (SkillPathRequiredException) thrown;
                    assertThat(required.candidates()).extracting("path").containsExactly("skill-a", "skill-b");
                    assertThat(required.candidates()).extracting("name").containsExactly("skill-a", "skill-b");
                });
    }

    @Test
    void read_multiSkillWithPathLocatesSingleSkill() throws IOException {
        byte[] zip = zip("repo-sha/skill-a/SKILL.md", skillMd("skill-a"),
                "repo-sha/skill-b/SKILL.md", skillMd("skill-b"));

        SkillPackage pkg = reader.read(zip, "repo.zip", "skill-b");

        assertThat(pkg.frontmatter().name()).isEqualTo("skill-b");
    }

    @Test
    void read_unknownPathIsAmbiguous() throws IOException {
        byte[] zip = zip("skill-a/SKILL.md", skillMd("skill-a"));

        assertThatThrownBy(() -> reader.read(zip, "repo.zip", "missing"))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.SKILL_PACKAGE_AMBIGUOUS));
    }

    @Test
    void read_rejectsPathTraversalEntry() throws IOException {
        byte[] zip = zip("skill-a/SKILL.md", skillMd("skill-a"), "../evil.md", "x");

        assertThatThrownBy(() -> reader.read(zip, "repo.zip", ""))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.SKILL_PACKAGE_INVALID));
    }

    @Test
    void read_skipsUnsupportedFileWithWarning() throws IOException {
        byte[] zip = zip("skill-a/SKILL.md", skillMd("skill-a"), "skill-a/assets/logo.png", "binary");

        SkillPackage pkg = reader.read(zip, "repo.zip", "");

        assertThat(pkg.files()).isEmpty();
        assertThat(pkg.warnings()).extracting("code").containsExactly("SKIPPED_FILE");
    }

    @Test
    void read_rejectsCaseOnlyDuplicatePath() throws IOException {
        byte[] zip = zip("skill-a/SKILL.md", skillMd("skill-a"),
                "skill-a/a.md", "x",
                "skill-a/A.md", "y");

        assertThatThrownBy(() -> reader.read(zip, "repo.zip", ""))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> {
                    BusinessException business = (BusinessException) thrown;
                    assertThat(business.getErrorCode()).isEqualTo(ErrorCode.SKILL_PACKAGE_INVALID);
                    assertThat(String.valueOf(business.getArgs()[0])).contains("path case conflict");
                });
    }

    @Test
    void read_singleMarkdownFileUsesFileNameAsSkillName() {
        SkillPackage pkg = reader.read(skillMd("admin-page-builder").getBytes(UTF_8), "admin-page-builder.md", "");

        assertThat(pkg.frontmatter().name()).isEqualTo("admin-page-builder");
        assertThat(pkg.files()).isEmpty();
    }

    @Test
    void read_singleMarkdownFileNamedSkillMdAcceptsAnySkillName() {
        // 约定入口名 SKILL.md 是形态约定而不是名称，名称由 frontmatter 决定
        SkillPackage pkg = reader.read(skillMd("admin-page-builder").getBytes(UTF_8), "SKILL.md", "");

        assertThat(pkg.frontmatter().name()).isEqualTo("admin-page-builder");
        assertThat(pkg.files()).isEmpty();
    }

    @Test
    void read_singleMarkdownFileWithMismatchedNameIsRejected() {
        byte[] markdown = skillMd("admin-page-builder").getBytes(UTF_8);

        assertThatThrownBy(() -> reader.read(markdown, "other-skill.md", ""))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getArgs()).containsExactly("name"));
    }

    @Test
    void read_warnsWhenDirectoryNameDiffersFromFrontmatterName() throws IOException {
        byte[] zip = zip("wrapped-skill/SKILL.md", skillMd("admin-page-builder"));

        SkillPackage pkg = reader.read(zip, "repo.zip", "");

        assertThat(pkg.warnings()).extracting("code").contains("NAME_DIR_MISMATCH");
    }

    @Test
    void read_githubZipballWithDeepUnrelatedFilesReturnsCandidates() throws IOException {
        byte[] zip = zip(
                "vercel-labs-agent-skills-5a37a63/skills/vercel-optimize/SKILL.md",
                skillMd("vercel-optimize"),
                "vercel-labs-agent-skills-5a37a63/skills/web-design-guidelines/SKILL.md",
                skillMd("web-design-guidelines"),
                "vercel-labs-agent-skills-5a37a63/packages/vercel-optimize-tests/test/fixtures/"
                        + "real-cli-output/README.md",
                "# fixture\n");

        assertThatThrownBy(() -> reader.read(zip, "repo.zip", ""))
                .isInstanceOf(SkillPathRequiredException.class)
                .satisfies(thrown -> {
                    SkillPathRequiredException required = (SkillPathRequiredException) thrown;
                    assertThat(required.candidates()).extracting("path")
                            .containsExactly("skills/vercel-optimize", "skills/web-design-guidelines");
                });
    }

    @Test
    void read_githubZipballDeepUnrelatedFilesAreWarnedNotRejected() throws IOException {
        byte[] zip = zip(
                "vercel-labs-agent-skills-5a37a63/skills/vercel-optimize/SKILL.md",
                skillMd("vercel-optimize"),
                "vercel-labs-agent-skills-5a37a63/skills/vercel-optimize/references/api.md", "# API\n",
                "vercel-labs-agent-skills-5a37a63/packages/vercel-optimize-tests/test/fixtures/"
                        + "real-cli-output/README.md",
                "# fixture\n");

        SkillPackage pkg = reader.read(zip, "repo.zip", "skills/vercel-optimize");

        assertThat(pkg.frontmatter().name()).isEqualTo("vercel-optimize");
        assertThat(pkg.files()).extracting("path").containsExactly("references/api.md");
        assertThat(pkg.warnings()).extracting("code").contains("RESOURCE_OUTSIDE_BUNDLE");
    }

    @Test
    void read_ignoresDeepDirectoryEntries() throws IOException {
        byte[] zip = zip(
                "repo-sha/skills/foo/SKILL.md", skillMd("foo"),
                "repo-sha/packages/a/b/c/d/e/f/", "");

        SkillPackage pkg = reader.read(zip, "repo.zip", "skills/foo");

        assertThat(pkg.frontmatter().name()).isEqualTo("foo");
        assertThat(pkg.files()).isEmpty();
    }

    @Test
    void read_rejectsSkillResourceExceedingConfiguredDepth() throws IOException {
        byte[] zip = zip(
                "repo-sha/skills/foo/SKILL.md", skillMd("foo"),
                "repo-sha/skills/foo/a/b/c/d/e/f.md", "# deep\n");

        assertThatThrownBy(() -> reader.read(zip, "repo.zip", "skills/foo"))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getArgs()[0].toString())
                        .contains("path depth"));
    }

    @Test
    void read_unrelatedOversizedFileIsWarnedNotRejected() throws IOException {
        byte[] zip = zip(
                "repo-sha/skills/foo/SKILL.md", skillMd("foo"),
                "repo-sha/packages/fixtures/metrics.json", "x".repeat(200));

        SkillPackage pkg = readerWithSmallFileLimit(DataSize.ofBytes(100))
                .read(zip, "repo.zip", "skills/foo");

        assertThat(pkg.frontmatter().name()).isEqualTo("foo");
        assertThat(pkg.warnings()).extracting("code").contains("RESOURCE_OUTSIDE_BUNDLE");
    }

    @Test
    void read_rejectsOversizedSkillResource() throws IOException {
        byte[] zip = zip(
                "repo-sha/skills/foo/SKILL.md", skillMd("foo"),
                "repo-sha/skills/foo/references/metrics.json", "x".repeat(200));

        assertThatThrownBy(() -> readerWithSmallFileLimit(DataSize.ofBytes(100))
                .read(zip, "repo.zip", "skills/foo"))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.FILE_SIZE_EXCEEDED));
    }

    @Test
    void read_customTextExtensionsTakeEffect() throws IOException {
        byte[] zip = zip(
                "repo-sha/skills/foo/SKILL.md", skillMd("foo"),
                "repo-sha/skills/foo/data.bin", "text\n",
                "repo-sha/skills/foo/notes.json", "{}\n");

        SkillImportProperties properties = new SkillImportProperties(null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, List.of("bin"));
        SkillPackageReader custom = new SkillPackageReader(properties,
                new SkillFrontmatterParser(properties,
                        new SkillMetadataCodec(new ExtParamsCodec(new ObjectMapper()))));

        SkillPackage pkg = custom.read(zip, "repo.zip", "skills/foo");

        assertThat(pkg.frontmatter().name()).isEqualTo("foo");
        assertThat(pkg.files()).extracting("path").containsExactly("data.bin");
        assertThat(pkg.warnings()).extracting("code").contains("SKIPPED_FILE");
    }
}
