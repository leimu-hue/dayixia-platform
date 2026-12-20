package com.dayixia.ai.workspace.api;

import com.dayixia.ai.skill.api.model.SkillCatalogItemVO;
import com.dayixia.ai.workspace.api.model.*;

import java.util.Collection;
import java.util.List;

/**
 * 会话感知技能目录、加载与历史回放契约。
 */
public interface SessionSkillCatalog {

    /**
     * 按名称加载技能正文；按会话冻结当前发布版本并返回版本使用元信息。
     *
     * @param sessionId    会话 ID
     * @param name         技能名称
     * @param mountedNames 当前智能体挂载的技能名集合
     * @return 渲染后的技能正文与使用元信息
     */
    SkillLoadResult loadForSession(Long sessionId, String name, Collection<String> mountedNames);

    /**
     * 读取技能资源文件正文；按会话冻结当前发布版本并返回版本使用元信息。
     *
     * @param sessionId    会话 ID
     * @param name         技能名称
     * @param path         技能内资源相对路径
     * @param mountedNames 当前智能体挂载的技能名集合
     * @return 资源正文与使用元信息
     */
    SkillResourceResult readResourceForSession(Long sessionId, String name, String path,
                                               Collection<String> mountedNames);

    /**
     * 按技能名列表逐个加载正文并以空行拼接。
     *
     * @param sessionId    会话 ID
     * @param names        技能名称集合
     * @param mountedNames 当前智能体挂载的技能名集合
     * @return 拼接后的技能正文
     */
    String renderForNames(Long sessionId, Collection<String> names, Collection<String> mountedNames);

    /**
     * 列出会话可用技能目录条目；已冻结技能优先使用冻结描述快照。
     *
     * @param sessionId    会话 ID
     * @param mountedNames 当前智能体挂载的技能名集合
     * @return 技能目录条目列表
     */
    List<SkillCatalogItemVO> listForSession(Long sessionId, Collection<String> mountedNames);

    /**
     * 渲染会话可用技能目录文本，无可用技能返回空串。
     *
     * @param sessionId    会话 ID
     * @param mountedNames 当前智能体挂载的技能名集合
     * @return 技能目录系统提示文本
     */
    String renderCatalog(Long sessionId, Collection<String> mountedNames);

    /**
     * 按记录版本重读历史技能结果原文；版本不可用或校验不一致时返回占位文本。
     *
     * @param request            历史回放重读请求
     * @param mountedSkillNames  当前智能体挂载的技能名集合
     * @return 重读结果或占位结果
     */
    SkillReplayResult reloadForReplay(SkillReplayRequest request, Collection<String> mountedSkillNames);
}
