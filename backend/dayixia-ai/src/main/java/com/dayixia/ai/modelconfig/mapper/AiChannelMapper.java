package com.dayixia.ai.modelconfig.mapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dayixia.ai.modelconfig.entity.AiChannel;

import java.util.Collection;
import java.util.List;

/**
 * 接入通道数据访问。
 *
 * <p>查询一律条件构造器 + 绑定参数，显式指定返回列；逻辑删除条件由 MyBatis-Plus 自动追加。
 */
public interface AiChannelMapper extends BaseMapper<AiChannel> {

    private static LambdaQueryWrapper<AiChannel> selectColumns() {
        return new LambdaQueryWrapper<AiChannel>()
                .select(AiChannel::getId, AiChannel::getBrand, AiChannel::getName, AiChannel::getProtocol,
                        AiChannel::getBaseUrl, AiChannel::getApiKeyCipher, AiChannel::getExtParams,
                        AiChannel::getStatus, AiChannel::getSort, AiChannel::getCreateTime,
                        AiChannel::getUpdateTime);
    }

    /**
     * 查询全部未删除通道，按品牌、排序值、ID 升序。
     *
     * @return 通道列表
     */
    default List<AiChannel> selectAllOrdered() {
        return selectList(selectColumns()
                .orderByAsc(AiChannel::getBrand)
                .orderByAsc(AiChannel::getSort)
                .orderByAsc(AiChannel::getId));
    }

    /**
     * 按名称查询通道（唯一性校验用，仅返回 ID 与名称，不读取密钥）。
     *
     * @param name 通道名称
     * @return 通道记录；不存在返回 null
     */
    default AiChannel selectByName(String name) {
        return selectOne(new LambdaQueryWrapper<AiChannel>()
                .select(AiChannel::getId, AiChannel::getName)
                .eq(AiChannel::getName, name));
    }

    /**
     * 按 ID 集合批量查询通道 ID 与名称（模型分页回填通道名，避免逐行查库）。
     *
     * @param ids 通道 ID 集合
     * @return 仅含 ID 与名称的通道列表
     */
    default List<AiChannel> selectNamesByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapper<AiChannel>()
                .select(AiChannel::getId, AiChannel::getName)
                .in(AiChannel::getId, ids));
    }

    /**
     * 按 ID 集合批量查询通道状态（模型可用性判断用）。
     *
     * @param ids 通道 ID 集合
     * @return 仅含 ID 与状态的通道列表
     */
    default List<AiChannel> selectStatusByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapper<AiChannel>()
                .select(AiChannel::getId, AiChannel::getStatus)
                .in(AiChannel::getId, ids));
    }
}
