package com.dayixia.ai.skill.service;

import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.domain.SkillFrontmatter;
import com.dayixia.ai.skill.domain.SkillPackage;
import com.dayixia.ai.skill.domain.SkillSourcePayload;
import com.dayixia.ai.skill.domain.SkillWriteResult;
import com.dayixia.ai.skill.impl.SkillVersionService;
import com.dayixia.ai.skill.api.model.SkillVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SkillPackageWriterTest {

    @Mock
    private SkillVersionService versionService;

    @Test
    void write_delegatesPackageToVersionServiceWithOperator() {
        SkillPackageWriter writer = new SkillPackageWriter(versionService);
        SkillPackage pkg = new SkillPackage(new SkillFrontmatter("sample-skill", "desc", "", "{}"),
                "# body", List.of(), List.of());
        SkillSourcePayload source = new SkillSourcePayload(SkillSourceType.UPLOAD, "", "", "");
        SkillVO skill = new SkillVO(1L, "sample-skill", "", "", 1, 0, "UPLOAD", "", 0, 0, 0,
                0L, 3L, "", "");
        SkillWriteResult expected = new SkillWriteResult(skill, true, true, List.of());
        when(versionService.writeImportedPackage(pkg, source, "", true, 7L)).thenReturn(expected);

        SkillWriteResult result = writer.write(pkg, source, "", true, 7L);

        assertThat(result).isSameAs(expected);
        verify(versionService).writeImportedPackage(pkg, source, "", true, 7L);
    }
}
