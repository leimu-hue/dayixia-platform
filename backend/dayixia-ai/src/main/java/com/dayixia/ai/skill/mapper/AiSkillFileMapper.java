package com.dayixia.ai.skill.mapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dayixia.ai.skill.entity.AiSkillFile;

import java.util.List;

/**
 * 技能资源索引数据访问。
 *
 * <p>只读写路径、大小与摘要，不存文件内容；覆盖导入时物理删除旧行再插入新行。
 */
public interface AiSkillFileMapper extends BaseMapper<AiSkillFile> {

    /**
     * 按技能查询资源索引，按路径升序，只读路径、大小与摘要。
     *
     * @param skillId 技能 ID
     * @return 资源索引列表
     */
    default List<AiSkillFile> selectBySkillId(Long skillId) {
        return selectList(new LambdaQueryWrapper<AiSkillFile>()
                .select(AiSkillFile::getId, AiSkillFile::getPath, AiSkillFile::getSize, AiSkillFile::getSha256)
                .eq(AiSkillFile::getSkillId, skillId)
                .orderByAsc(AiSkillFile::getPath));
    }

    /**
     * 物理删除技能的全部资源索引行（覆盖导入与技能删除共用）。
     *
     * @param skillId 技能 ID
     * @return 受影响行数
     */
    default int deleteBySkillId(Long skillId) {
        return delete(new LambdaQueryWrapper<AiSkillFile>().eq(AiSkillFile::getSkillId, skillId));
    }
}
