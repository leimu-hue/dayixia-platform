package com.dayixia.ai.skill.web;

import com.dayixia.ai.skill.api.model.*;
import com.dayixia.ai.skill.service.SkillImportService;
import com.dayixia.ai.skill.service.SkillService;
import com.dayixia.common.GlobalExceptionHandler;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 管理端技能接口层测试（对应测试计划 2.9）：参数绑定、响应结构与多段路径。
 */
@ExtendWith(MockitoExtension.class)
class AdminSkillControllerTest {

    @Mock
    private SkillService skillService;
    @Mock
    private SkillImportService importService;

    private MockMvc mockMvc;

    private static SkillVO skillVO() {
        return new SkillVO(1L, "admin-page-builder", "desc", "when", 1, 0, "GITHUB",
                "https://github.com/dayixia/skills", 3, 18422, 2, "2026-12-06 10:00:00", "2026-12-06 10:00:00");
    }

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasename("messages");
        messageSource.setDefaultEncoding("UTF-8");
        Locale.setDefault(Locale.ENGLISH);
        mockMvc = MockMvcBuilders.standaloneSetup(new AdminSkillController(skillService, importService))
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
    void importUpload_bindsMultipartAndReturnsResult() throws Exception {
        when(importService.importUpload(any(), eq("admin-page-builder"), eq(true)))
                .thenReturn(new SkillImportResultVO(skillVO(), true, true, false, List.of(), List.of()));
        MockMultipartFile file = new MockMultipartFile("file", "admin-page-builder.zip",
                "application/zip", "PK".getBytes(UTF_8));

        mockMvc.perform(multipart("/api/admin/ai/skills/import")
                        .file(file)
                        .param("path", "admin-page-builder")
                        .param("overwrite", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.created").value(true))
                .andExpect(jsonPath("$.data.skill.name").value("admin-page-builder"));
    }

    @Test
    void importRemote_bindsBodyAndValidatesUrl() throws Exception {
        when(importService.importRemote(any())).thenReturn(
                new SkillImportResultVO(null, false, false, true, List.of(), List.of()));

        mockMvc.perform(post("/api/admin/ai/skills/import/remote")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"url":"https://github.com/dayixia/skills/tree/main/admin-page-builder","overwrite":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.needPath").value(true));

        ArgumentCaptor<SkillRemoteImportRequest> captor = ArgumentCaptor.forClass(SkillRemoteImportRequest.class);
        verify(importService).importRemote(captor.capture());
        assertThat(captor.getValue().overwrite()).isTrue();
    }

    @Test
    void importRemote_blankUrlIsParamInvalid() throws Exception {
        mockMvc.perform(post("/api/admin/ai/skills/import/remote")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"\"}"))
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
    void update_bindsEditableFields() throws Exception {
        when(skillService.update(eq(1L), any())).thenReturn(skillVO());

        mockMvc.perform(put("/api/admin/ai/skills/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"新描述\",\"sort\":10}"))
                .andExpect(status().isOk());

        ArgumentCaptor<SkillUpdateRequest> captor = ArgumentCaptor.forClass(SkillUpdateRequest.class);
        verify(skillService).update(eq(1L), captor.capture());
        assertThat(captor.getValue().description()).isEqualTo("新描述");
        assertThat(captor.getValue().sort()).isEqualTo(10);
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
    void resync_returnsImportResult() throws Exception {
        when(importService.resync(1L)).thenReturn(
                new SkillImportResultVO(skillVO(), false, true, false, List.of(), List.of()));

        mockMvc.perform(post("/api/admin/ai/skills/1/resync"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.changed").value(true));
    }
}
