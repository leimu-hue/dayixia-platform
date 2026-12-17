package com.dayixia.ai.skill.web;

import com.dayixia.ai.skill.api.model.*;
import com.dayixia.ai.skill.domain.SkillSourceCommand;
import com.dayixia.ai.skill.impl.SkillVersionService;
import com.dayixia.ai.skill.service.SkillImportService;
import com.dayixia.ai.skill.service.SkillService;
import com.dayixia.ai.skill.staging.service.SkillBatchCommitService;
import com.dayixia.ai.skill.staging.service.SkillStagingService;
import com.dayixia.common.GlobalExceptionHandler;
import com.dayixia.common.OperatorProvider;
import com.dayixia.common.PageResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Locale;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 管理端技能接口层测试（对应测试计划 2.9）：参数绑定、响应结构与多段路径。
 *
 * <p>批次链路只保留「准备 → 勾选 → 提交」三个动作，旧的单次导入接口已下线。
 */
@ExtendWith(MockitoExtension.class)
class AdminSkillControllerTest {

    private static final String BATCH_ID = "0123456789abcdef0123456789abcdef";

    @Mock
    private SkillService skillService;
    @Mock
    private SkillVersionService versionService;
    @Mock
    private SkillImportService importService;
    @Mock
    private SkillStagingService stagingService;
    @Mock
    private SkillBatchCommitService commitService;
    @Mock
    private OperatorProvider operatorProvider;

    private MockMvc mockMvc;

    private static SkillVO skillVO() {
        return new SkillVO(1L, "admin-page-builder", "desc", "when", 1, 0, "GITHUB",
                "https://github.com/dayixia/skills", 3, 18422, 2, "2026-12-06 10:00:00", "2026-12-06 10:00:00");
    }

    private static SkillBatchVO batchVO() {
        return new SkillBatchVO(BATCH_ID, "SELECTABLE", "UPLOAD", "skills.zip", "", "", "", "2026-12-07 10:00:00",
                List.of(new SkillBatchCandidateVO("1", "admin-page-builder", "admin-page-builder", 3, "READY", "",
                        "NONE", null)),
                1, 1, 0, List.of());
    }

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasename("messages");
        messageSource.setDefaultEncoding("UTF-8");
        Locale.setDefault(Locale.ENGLISH);
        // 仅批次链路读取当前操作人，其余用例不触发该桩方法，故不加严格校验
        lenient().when(operatorProvider.currentUserId()).thenReturn(7L);
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new AdminSkillController(skillService, versionService, importService, stagingService,
                                commitService, operatorProvider))
                .setControllerAdvice(new GlobalExceptionHandler(messageSource))
                .build();
    }

    @Test
    void page_bindsQueryAndReturnsPageStructure() throws Exception {
        when(skillService.page(any())).thenReturn(new PageResult<>(1, 1, 10, List.of(skillVO())));

        mockMvc.perform(get("/api/admin/ai/skills")
                        .param("page", "1")
                        .param("size", "10")
                        .param("keyword", "admin")
                        .param("status", "1")
                        .param("sourceType", "GITHUB"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list[0].name").value("admin-page-builder"))
                .andExpect(jsonPath("$.data.list[0].sourceType").value("GITHUB"));

        ArgumentCaptor<SkillPageQuery> captor = ArgumentCaptor.forClass(SkillPageQuery.class);
        verify(skillService).page(captor.capture());
        assertThat(captor.getValue()).isEqualTo(new SkillPageQuery(1, 10, "admin", 1, "GITHUB"));
    }

    @Test
    void page_defaultsPagingToFirstPageAndSize10() throws Exception {
        when(skillService.page(any())).thenReturn(new PageResult<>(0, 1, 10, List.of()));

        mockMvc.perform(get("/api/admin/ai/skills"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list").isEmpty());

        ArgumentCaptor<SkillPageQuery> captor = ArgumentCaptor.forClass(SkillPageQuery.class);
        verify(skillService).page(captor.capture());
        assertThat(captor.getValue()).isEqualTo(new SkillPageQuery(1, 10, null, null, null));
    }

    @Test
    void prepareUpload_bindsMultipartAndReturnsBatch() throws Exception {
        when(stagingService.prepare(any(), eq(7L))).thenReturn(batchVO());
        MockMultipartFile file = new MockMultipartFile("file", "skills.zip", "application/zip",
                "PK".getBytes(UTF_8));

        mockMvc.perform(multipart("/api/admin/ai/skills/imports/upload").file(file))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.batchId").value(BATCH_ID))
                .andExpect(jsonPath("$.data.status").value("SELECTABLE"))
                .andExpect(jsonPath("$.data.candidates[0].candidateId").value("1"))
                .andExpect(jsonPath("$.data.candidates[0].path").value("admin-page-builder"));

        ArgumentCaptor<SkillSourceCommand> captor = ArgumentCaptor.forClass(SkillSourceCommand.class);
        verify(stagingService).prepare(captor.capture(), eq(7L));
        assertThat(captor.getValue().file().getOriginalFilename()).isEqualTo("skills.zip");
        assertThat(captor.getValue().url()).isNull();
    }

    @Test
    void prepareRemote_bindsBodyAndDelegatesToStaging() throws Exception {
        when(stagingService.prepare(any(), eq(7L))).thenReturn(batchVO());

        mockMvc.perform(post("/api/admin/ai/skills/imports/remote")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"url":"https://github.com/dayixia/skills","ref":"main","path":"skills/react"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SELECTABLE"));

        ArgumentCaptor<SkillSourceCommand> captor = ArgumentCaptor.forClass(SkillSourceCommand.class);
        verify(stagingService).prepare(captor.capture(), eq(7L));
        assertThat(captor.getValue().file()).isNull();
        assertThat(captor.getValue().url()).isEqualTo("https://github.com/dayixia/skills");
        assertThat(captor.getValue().ref()).isEqualTo("main");
        assertThat(captor.getValue().path()).isEqualTo("skills/react");
    }

    @Test
    void prepareRemote_blankUrlIsParamInvalid() throws Exception {
        mockMvc.perform(post("/api/admin/ai/skills/imports/remote")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));
    }

    @Test
    void resumableBatches_returnsSummaryList() throws Exception {
        when(stagingService.listResumable(7L)).thenReturn(List.of(new SkillBatchSummaryVO(BATCH_ID, "PARTIAL",
                "UPLOAD", "skills.zip", "", "", "", 2, "2026-12-07 10:00:00", "2026-12-06 10:00:00")));

        mockMvc.perform(get("/api/admin/ai/skills/imports"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.batches[0].batchId").value(BATCH_ID))
                .andExpect(jsonPath("$.data.batches[0].status").value("PARTIAL"))
                .andExpect(jsonPath("$.data.batches[0].candidateTotal").value(2));
    }

    @Test
    void batch_bindsPagingAndReturnsCandidates() throws Exception {
        when(stagingService.get(eq(BATCH_ID), anyInt(), any(), eq(7L))).thenReturn(batchVO());

        mockMvc.perform(get("/api/admin/ai/skills/imports/" + BATCH_ID)
                        .param("candidatePage", "2")
                        .param("candidateSize", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.candidateTotal").value(1))
                .andExpect(jsonPath("$.data.candidatePage").value(1));

        verify(stagingService).get(BATCH_ID, 2, 20, 7L);
    }

    @Test
    void abandonBatch_releasesBatchAndReturnsEmptyData() throws Exception {
        mockMvc.perform(delete("/api/admin/ai/skills/imports/" + BATCH_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        verify(stagingService).abandon(BATCH_ID, 7L);
    }

    @Test
    void commitBatch_bindsPathsAndOverwrite() throws Exception {
        when(commitService.commit(eq(BATCH_ID), any(), eq(7L))).thenReturn(new SkillBatchCommitResultVO(BATCH_ID,
                "COMMITTED", 1, 1, 0, List.of(new SkillBatchItemResultVO("1", "admin-page-builder",
                "admin-page-builder", "CREATED", skillVO(), null, "", List.of()))));

        mockMvc.perform(post("/api/admin/ai/skills/imports/" + BATCH_ID + "/commit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"candidateIds":["1"],"overwrite":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.batchStatus").value("COMMITTED"))
                .andExpect(jsonPath("$.data.items[0].status").value("CREATED"))
                .andExpect(jsonPath("$.data.items[0].skill.name").value("admin-page-builder"));

        ArgumentCaptor<SkillBatchCommitRequest> captor = ArgumentCaptor.forClass(SkillBatchCommitRequest.class);
        verify(commitService).commit(eq(BATCH_ID), captor.capture(), eq(7L));
        assertThat(captor.getValue().candidateIds()).containsExactly("1");
        assertThat(captor.getValue().overwrite()).isTrue();
    }

    @Test
    void commitBatch_emptyPathsIsParamInvalid() throws Exception {
        mockMvc.perform(post("/api/admin/ai/skills/imports/" + BATCH_ID + "/commit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"candidateIds\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));
    }

    @Test
    void resource_bindsRemainingPath() throws Exception {
        when(skillService.readResource(1L, "/references/table.md"))
                .thenReturn(new SkillResourceVO("references/table.md", "# 表格", 8));

        mockMvc.perform(get("/api/admin/ai/skills/1/files/references/table.md"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.path").value("references/table.md"));

        verify(skillService).readResource(1L, "/references/table.md");
    }

    @Test
    void update_oldMetadataRouteIsUnavailable() throws Exception {
        mockMvc.perform(put("/api/admin/ai/skills/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"new\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void versions_bindsStateAndPaging() throws Exception {
        when(versionService.listVersions(1L, "EDIT", 2, 20)).thenReturn(new PageResult<>(0, 2, 20, List.of()));

        mockMvc.perform(get("/api/admin/ai/skills/1/versions")
                        .param("status", "EDIT").param("page", "2").param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(2))
                .andExpect(jsonPath("$.data.size").value(20));

        verify(versionService).listVersions(1L, "EDIT", 2, 20);
    }

    @Test
    void changeStatus_invalidStatusIsParamInvalid() throws Exception {
        mockMvc.perform(put("/api/admin/ai/skills/1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));
    }

    @Test
    void delete_returnsEmptyData() throws Exception {
        mockMvc.perform(delete("/api/admin/ai/skills/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        verify(skillService).delete(1L);
    }

    @Test
    void resync_returnsResyncResult() throws Exception {
        when(importService.resync(1L)).thenReturn(new SkillResyncResultVO(skillVO(), true, List.of()));

        mockMvc.perform(post("/api/admin/ai/skills/1/resync"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.changed").value(true))
                .andExpect(jsonPath("$.data.skill.name").value("admin-page-builder"));
    }
}
