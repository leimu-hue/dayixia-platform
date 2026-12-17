package com.dayixia.ai.skill.service;

import com.dayixia.ai.skill.domain.SkillPackage;
import com.dayixia.ai.skill.domain.SkillSourcePayload;
import com.dayixia.ai.skill.domain.SkillWriteResult;
import com.dayixia.ai.skill.impl.SkillVersionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 技能包导入入口；包内容统一委托版本领域写入，且只写入编辑版本。
 */
@Service
@RequiredArgsConstructor
public class SkillPackageWriter {

    private final SkillVersionService versionService;

    public SkillWriteResult write(SkillPackage pkg, SkillSourcePayload source, String sourcePath,
                                  boolean overwrite) {
        return write(pkg, source, sourcePath, overwrite, 0L);
    }

    public SkillWriteResult write(SkillPackage pkg, SkillSourcePayload source, String sourcePath,
                                  boolean overwrite, Long operatorId) {
        return versionService.writeImportedPackage(pkg, source, sourcePath, overwrite, operatorId);
    }
}
