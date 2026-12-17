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

    default List<AiSkillFile> selectByVersionId(Long versionId) {
        return selectList(new LambdaQueryWrapper<AiSkillFile>()
                .select(AiSkillFile::getId, AiSkillFile::getSkillId, AiSkillFile::getVersionId,
                        AiSkillFile::getPath, AiSkillFile::getSize, AiSkillFile::getSha256)
                .eq(AiSkillFile::getVersionId, versionId)
                .orderByAsc(AiSkillFile::getPath));
    }

    default AiSkillFile selectByVersionIdAndPath(Long versionId, String path) {
        return selectOne(new LambdaQueryWrapper<AiSkillFile>()
                .select(AiSkillFile::getId, AiSkillFile::getSkillId, AiSkillFile::getVersionId,
                        AiSkillFile::getPath, AiSkillFile::getSize, AiSkillFile::getSha256)
                .eq(AiSkillFile::getVersionId, versionId)
                .eq(AiSkillFile::getPath, path));
    }

    default void deleteByVersionId(Long versionId) {
        delete(new LambdaQueryWrapper<AiSkillFile>().eq(AiSkillFile::getVersionId, versionId));
    }
}
