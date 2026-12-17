package com.dayixia.server.ai;

import com.dayixia.server.support.IntegrationTestBase;
import com.dayixia.server.support.LoginSession;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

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
 * 技能导入回归：新建与覆盖只写 edit，发布后版本递增，删除后名称可复用。
 *
 * <p>导入链路已改为「准备批次 → 勾选提交」，验证的是迁移产物（生成列 {@code active_name} + 唯一索引）
 * 与文件落盘的真实行为，而不是服务层的「先查后插」。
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

    private static String batchIdOf(String body) {
        int index = body.indexOf("\"batchId\":\"");
        assertThat(index).isGreaterThan(0);
        int start = index + "\"batchId\":\"".length();
        int end = body.indexOf('"', start);
        return body.substring(start, end);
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

    private String candidateIdOf(String batchId) {
        return jdbcTemplate.queryForObject(
                "select id from ai_skill_import_candidate where batch_id = ?", String.class, batchId);
    }

    @Test
    void importDeleteReimport_writesEditAndPublishesMonotonicVersions() throws Exception {
        LoginSession admin = login(SEED_ADMIN_ACCOUNT, SEED_ADMIN_PASSWORD);

        String first = prepareBatch(admin, "v1").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SELECTABLE"))
                .andExpect(jsonPath("$.data.candidates[0].candidateId").isNotEmpty())
                .andExpect(jsonPath("$.data.candidates[0].path").value(SKILL_NAME))
                .andExpect(jsonPath("$.data.candidates[0].status").value("READY"))
                .andReturn().getResponse().getContentAsString(UTF_8);
        String firstBatch = batchIdOf(first);
        Long adminId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_user WHERE username = ?", Long.class, SEED_ADMIN_ACCOUNT);

        commit(admin, firstBatch, false).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.batchStatus").value("COMMITTED"))
                .andExpect(jsonPath("$.data.items[0].status").value("CREATED"))
                .andExpect(jsonPath("$.data.items[0].skill.revision").value(0))
                .andExpect(jsonPath("$.data.items[0].skill.currentVersionId").value(0));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT update_user_id FROM ai_skill_import_candidate WHERE batch_id = ?", Long.class, firstBatch))
                .isEqualTo(adminId);

        MvcResult initialPage = mockMvc.perform(get("/api/admin/ai/skills").param("keyword", SKILL_NAME)
                        .with(admin.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list[0].editVersionId").isNotEmpty())
                .andReturn();
        long skillId = skillIdOf(initialPage);
        publish(admin, skillId).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.revision").value(1))
                .andExpect(jsonPath("$.data.current").value(true));
        Long publishedVersionId = jdbcTemplate.queryForObject(
                "SELECT current_version_id FROM ai_skill WHERE id = ?", Long.class, skillId);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT update_user_id FROM ai_skill WHERE id = ?", Long.class, skillId)).isEqualTo(adminId);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT update_user_id FROM ai_skill_version WHERE id = ?", Long.class, publishedVersionId))
                .isEqualTo(adminId);

        // 同名未覆盖：该项记为冲突，批次停在 PARTIAL 且保持占用
        String second = prepareBatch(admin, "v2").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(UTF_8);
        String secondBatch = batchIdOf(second);
        commit(admin, secondBatch, false).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.batchStatus").value("PARTIAL"))
                .andExpect(jsonPath("$.data.items[0].status").value("CONFLICT"))
                .andExpect(jsonPath("$.data.items[0].errorCode").value(40906));

        // PARTIAL 未释放槽位：新的准备请求被单活跃批次约束拒绝
        prepareBatch(admin, "v1").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(42233));

        // 重试同一批次并覆盖：版本升一级，槽位释放
        commit(admin, secondBatch, true).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.batchStatus").value("COMMITTED"))
                .andExpect(jsonPath("$.data.items[0].status").value("UPDATED"))
                .andExpect(jsonPath("$.data.items[0].skill.revision").value(1));

        publish(admin, skillId).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.revision").value(2))
                .andExpect(jsonPath("$.data.current").value(true));

        MvcResult page = mockMvc.perform(get("/api/admin/ai/skills").param("keyword", SKILL_NAME)
                        .with(admin.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list[0].fileCount").value(1))
                .andExpect(jsonPath("$.data.list[0].revision").value(2))
                .andReturn();
        skillId = skillIdOf(page);

        mockMvc.perform(get("/api/admin/ai/skills/" + skillId + "/versions").with(admin.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list[0].revision").value(2))
                .andExpect(jsonPath("$.data.list[0].status").value("PUBLISHED"));

        mockMvc.perform(delete("/api/admin/ai/skills/" + skillId).with(admin.authorize()))
                .andExpect(status().isOk());

        String third = prepareBatch(admin, "v1").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(UTF_8);
        commit(admin, batchIdOf(third), false).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].status").value("CREATED"))
                .andExpect(jsonPath("$.data.items[0].skill.revision").value(0));
        long reimportedId = jdbcTemplate.queryForObject(
                "select id from ai_skill where name = ? and is_deleted = 0", Long.class, SKILL_NAME);
        publish(admin, reimportedId).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.revision").value(1));
    }

    @Test
    void preparingBatchIsListedAndAbandonableWithoutDeletingArchive() throws Exception {
        LoginSession admin = login(SEED_ADMIN_ACCOUNT, SEED_ADMIN_PASSWORD);

        String prepared = prepareBatch(admin, "v1").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(UTF_8);
        String batchId = batchIdOf(prepared);

        // 模拟取源 / 扫描尚未结束：接口是同步完成的，构造不出真实的 PREPARING 中间态
        jdbcTemplate.update("update ai_skill_import_batch set status = 'PREPARING', candidate_total = 0 "
                + "where batch_id = ?", batchId);
        jdbcTemplate.update("delete from ai_skill_import_candidate where batch_id = ?", batchId);

        // 挡住新准备的批次必须出现在可继续列表里：否则弹窗给空白表单，点准备才 42233，放弃又无处可点
        Long packageResourceId = jdbcTemplate.queryForObject(
                "select package_resource_id from ai_skill_import_batch where batch_id = ?", Long.class, batchId);
        mockMvc.perform(get("/api/admin/ai/skills/imports").with(admin.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.batches.length()").value(1))
                .andExpect(jsonPath("$.data.batches[0].batchId").value(batchId))
                .andExpect(jsonPath("$.data.batches[0].status").value("PREPARING"))
                .andExpect(jsonPath("$.data.batches[0].candidateTotal").value(0));

        mockMvc.perform(delete("/api/admin/ai/skills/imports/" + batchId).with(admin.authorize()))
                .andExpect(status().isOk());

        // 放弃与原始包资源清理登记同事务，不等待物理资源删除
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from file_resource where id = ? and status = 'PENDING_DELETE'",
                Integer.class, packageResourceId)).isEqualTo(1);

        mockMvc.perform(get("/api/admin/ai/skills/imports").with(admin.authorize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.batches.length()").value(0));

        // 槽位已释放，可立即重新准备
        prepareBatch(admin, "v2").andExpect(status().isOk());
    }

    @Test
    void legacySingleSkillImportUrisAreOffline() throws Exception {
        LoginSession admin = login(SEED_ADMIN_ACCOUNT, SEED_ADMIN_PASSWORD);
        MockMultipartFile file = new MockMultipartFile("file", SKILL_NAME + ".zip", "application/zip",
                zip("v1"));

        // 旧单技能导入两个 URI 本期下线：映射已移除，应返回 404
        mockMvc.perform(multipart(HttpMethod.POST, "/api/admin/ai/skills/import")
                        .file(file)
                        .param("overwrite", "false")
                        .with(admin.authorize()))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/admin/ai/skills/import/remote")
                        .contentType("application/json")
                        .content("{\"url\":\"https://github.com/dayixia/skills\"}")
                        .with(admin.authorize()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/admin/ai/skills/batches").with(admin.authorize()))
                .andExpect(status().isNotFound());
    }

    private ResultActions prepareBatch(LoginSession admin, String bodyMarker) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", SKILL_NAME + ".zip", "application/zip",
                zip(bodyMarker));
        return mockMvc.perform(multipart(HttpMethod.POST, "/api/admin/ai/skills/imports/upload")
                .file(file)
                .with(admin.authorize()));
    }

    private ResultActions commit(LoginSession admin, String batchId, boolean overwrite) throws Exception {
        String body = "{\"candidateIds\":[\"%s\"],\"overwrite\":%s}".formatted(candidateIdOf(batchId), overwrite);
        return mockMvc.perform(post("/api/admin/ai/skills/imports/" + batchId + "/commit")
                .contentType("application/json")
                .content(body)
                .with(admin.authorize()));
    }

    private ResultActions publish(LoginSession admin, long skillId) throws Exception {
        return mockMvc.perform(post("/api/admin/ai/skills/" + skillId + "/edit-version/publish")
                .contentType("application/json")
                .content("{\"note\":\"integration release\"}")
                .with(admin.authorize()));
    }
}
