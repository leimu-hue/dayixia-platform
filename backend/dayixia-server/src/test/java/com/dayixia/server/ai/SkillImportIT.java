package com.dayixia.server.ai;

import com.dayixia.server.support.IntegrationTestBase;
import com.dayixia.server.support.LoginSession;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 技能导入回归：名称唯一只约束未删除记录、删除后名称可复用、覆盖导入升版本。
 *
 * <p>验证的是迁移产物（生成列 {@code active_name} + 唯一索引）与文件落盘的真实行为，
 * 而不是服务层的「先查后插」。
 */
class SkillImportIT extends IntegrationTestBase {

    private static final String SKILL_NAME = "it-skill";

    private static long skillIdOf(MvcResult result) throws Exception {
        String body = result.getResponse().getContentAsString(UTF_8);
        int index = body.indexOf("\"id\":");
        assertThat(index).isGreaterThan(0);
        int start = index + "\"id\":".length();
        int end = body.indexOf(',', start);
        return Long.parseLong(body.substring(start, end).trim());
    }

    private static byte[] zip(String bodyMarker) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            writeEntry(zip, SKILL_NAME + "/SKILL.md",
                    "---\nname: " + SKILL_NAME + "\ndescription: 集成测试技能\n---\n\n# 指令 " + bodyMarker + "\n");
            writeEntry(zip, SKILL_NAME + "/references/note.md", "# 备注\n");
        }
        return out.toByteArray();
    }

    private static void writeEntry(ZipOutputStream zip, String path, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(path));
        zip.write(content.getBytes(UTF_8));
        zip.closeEntry();
    }

    @Test
    void importDeleteReimport_reusesNameAndIncrementsRevisionOnOverwrite() throws Exception {
        LoginSession admin = login(SEED_ADMIN_ACCOUNT, SEED_ADMIN_PASSWORD);

        upload(admin, false, "v1").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.created").value(true))
                .andExpect(jsonPath("$.data.skill.revision").value(1));

        upload(admin, false, "v1").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(40906));

        upload(admin, true, "v2").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.created").value(false))
                .andExpect(jsonPath("$.data.changed").value(true))
                .andExpect(jsonPath("$.data.skill.revision").value(2));

        MvcResult page = mockMvc.perform(get("/api/admin/ai/skills").param("keyword", SKILL_NAME)
                        .with(admin.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list[0].fileCount").value(1))
                .andReturn();
        long skillId = skillIdOf(page);

        mockMvc.perform(delete("/api/admin/ai/skills/" + skillId).with(admin.authorize()))
                .andExpect(status().isOk());

        upload(admin, false, "v1").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.created").value(true))
                .andExpect(jsonPath("$.data.skill.revision").value(1));
    }

    private org.springframework.test.web.servlet.ResultActions upload(LoginSession admin, boolean overwrite,
                                                                      String bodyMarker) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", SKILL_NAME + ".zip", "application/zip",
                zip(bodyMarker));
        return mockMvc.perform(multipart(HttpMethod.POST, "/api/admin/ai/skills/import")
                .file(file)
                .param("overwrite", Boolean.toString(overwrite))
                .with(admin.authorize()));
    }
}
