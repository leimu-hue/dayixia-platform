package com.dayixia.ai.skill.importer.source;

import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.domain.SkillSourceCommand;
import com.dayixia.ai.skill.domain.SkillSourceDownload;
import com.dayixia.ai.skill.entity.AiSkill;

import java.io.OutputStream;
import java.util.Set;

/**
 * 取源策略：把「上传」与「远程」的差异收敛在实现类，导入主流程只依赖本接口。
 *
 * <p>取源统一以流式写入暂存文件，不再返回整包字节；新增非 HTTP 来源才需要新增实现，
 * 新增远程主机类型只需扩展枚举与远程策略内部规则。
 */
public interface SkillSourceStrategy {

    /**
     * 本策略负责的来源类型。
     *
     * @return 来源类型集合
     */
    Set<SkillSourceType> types();

    /**
     * 是否支持重新同步。
     *
     * @return 支持时为 true
     */
    boolean supportsResync();

    /**
     * 首次导入取源，内容写入统一资源草稿。
     *
     * @param command 取源入参
     * @param target  资源草稿输出流，由调用方关闭
     * @return 取源结果
     */
    SkillSourceDownload fetch(SkillSourceCommand command, OutputStream target);

    /**
     * 按库内来源信息重新拉取，内容写入统一资源草稿。
     *
     * @param skill  已保存的远程技能
     * @param target 资源草稿输出流，由调用方关闭
     * @return 取源结果
     */
    SkillSourceDownload resync(AiSkill skill, OutputStream target);
}
