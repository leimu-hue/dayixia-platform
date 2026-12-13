package com.dayixia.ai.skill.importer.source;

import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.domain.SkillSourceCommand;
import com.dayixia.ai.skill.domain.SkillSourceDownload;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.ai.skill.importer.RemoteSkillFetcher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.OutputStream;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 远程来源：GitHub 与通用 HTTPS 直链共用。
 *
 * <p>类型集合取枚举中 {@code remote = true} 的取值，新增远程类型自动纳入；
 * 地址形态差异由 {@link RemoteSkillFetcher} 承担，本类只做转发。
 */
@Component
@RequiredArgsConstructor
public class RemoteSkillSourceStrategy implements SkillSourceStrategy {

    private final RemoteSkillFetcher fetcher;

    @Override
    public Set<SkillSourceType> types() {
        return Arrays.stream(SkillSourceType.values())
                .filter(SkillSourceType::isRemote)
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public boolean supportsResync() {
        return true;
    }

    @Override
    public SkillSourceDownload fetch(SkillSourceCommand command, OutputStream target) {
        return fetcher.fetchTo(command.url(), command.ref(), command.path(), target);
    }

    @Override
    public SkillSourceDownload resync(AiSkill skill, OutputStream target) {
        return fetcher.fetchTo(skill.getSourceUrl(), skill.getSourceRef(), null, target);
    }
}
