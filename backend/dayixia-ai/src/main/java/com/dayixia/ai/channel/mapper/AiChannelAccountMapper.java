package com.dayixia.ai.channel.mapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.dayixia.ai.channel.api.enums.ChannelType;
import com.dayixia.ai.channel.entity.AiChannelAccount;
import com.dayixia.common.enums.EnabledStatus;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 渠道账号数据访问。
 *
 * <p>列表 / 详情只投影元数据与派生列 {@code credential_configured}，不读取凭证密文本体；
 * 逻辑删除条件由 MyBatis-Plus 自动追加。
 */
public interface AiChannelAccountMapper extends BaseMapper<AiChannelAccount> {

    /**
     * 元数据列 + 凭证配置派生列；不含 credential_cipher 与 is_deleted。
     */
    String SUMMARY_COLUMNS = "id, channel_type, account_key, display_name, status, ext_params, sort, "
            + "create_time, update_time, "
            + "CASE WHEN credential_cipher <> '' THEN 1 ELSE 0 END AS credential_configured";

    /**
     * 身份渠道策略使用的元数据列：不读取凭证密文与扩展参数。
     */
    String ACCESS_COLUMNS = "id, channel_type, account_key, display_name, status, sort";

    /**
     * 按渠道类型、状态、关键字分页，按类型、排序值、ID 升序。
     *
     * @param page        分页参数
     * @param channelType 渠道类型，可为空
     * @param status      状态，可为空
     * @param keyword     账号标识或展示名关键字，可为空
     * @return 分页结果
     */
    default IPage<AiChannelAccount> selectPageByCondition(IPage<AiChannelAccount> page, ChannelType channelType,
                                                          EnabledStatus status, String keyword) {
        QueryWrapper<AiChannelAccount> wrapper = new QueryWrapper<AiChannelAccount>().select(SUMMARY_COLUMNS);
        if (channelType != null) {
            wrapper.eq("channel_type", channelType.code());
        }
        if (status != null) {
            wrapper.eq("status", status.code());
        }
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(condition -> condition
                    .like("account_key", keyword)
                    .or()
                    .like("display_name", keyword));
        }
        wrapper.orderByAsc("channel_type").orderByAsc("sort").orderByAsc("id");
        return selectPage(page, wrapper);
    }

    /**
     * 查询全部已启用渠道账号摘要列，按渠道类型、排序值、ID 升序。
     *
     * @return 已启用账号列表，不包含凭证密文
     */
    default List<AiChannelAccount> selectEnabledAccessSummaries() {
        return selectList(new QueryWrapper<AiChannelAccount>()
                .select(ACCESS_COLUMNS)
                .eq("status", EnabledStatus.ENABLED.code())
                .orderByAsc("channel_type")
                .orderByAsc("sort")
                .orderByAsc("id"));
    }

    /**
     * 按 ID 查详情列。
     *
     * @param id 渠道账号 ID
     * @return 渠道账号；不存在返回 null
     */
    default AiChannelAccount selectDetailById(Long id) {
        return selectOne(new QueryWrapper<AiChannelAccount>()
                .select(SUMMARY_COLUMNS)
                .eq("id", id));
    }

    /**
     * 按 ID 查未删除账号（元数据列）。
     *
     * @param id 渠道账号 ID
     * @return 渠道账号；不存在返回 null
     */
    default AiChannelAccount selectActiveById(Long id) {
        return selectDetailById(id);
    }

    /**
     * 按类型与账号标识查未删除账号（元数据列）。
     *
     * @param channelType 渠道类型
     * @param accountKey  账号标识
     * @return 渠道账号；不存在返回 null
     */
    default AiChannelAccount selectActiveByTypeAndKey(ChannelType channelType, String accountKey) {
        return selectOne(new QueryWrapper<AiChannelAccount>()
                .select(SUMMARY_COLUMNS)
                .eq("channel_type", channelType.code())
                .eq("account_key", accountKey));
    }

    /**
     * 判断同类型下账号标识是否已被占用。
     *
     * @param channelType 渠道类型
     * @param accountKey  账号标识
     * @param excludeId   排除的账号 ID，可为空
     * @return 已占用返回 true
     */
    default boolean existsByTypeAndKey(ChannelType channelType, String accountKey, Long excludeId) {
        LambdaQueryWrapper<AiChannelAccount> wrapper = new LambdaQueryWrapper<AiChannelAccount>()
                .eq(AiChannelAccount::getChannelType, channelType)
                .eq(AiChannelAccount::getAccountKey, accountKey);
        if (excludeId != null) {
            wrapper.ne(AiChannelAccount::getId, excludeId);
        }
        return selectCount(wrapper) > 0;
    }

    /**
     * 锁定账号行（无害更新，MySQL 取行锁、SQLite 取写锁）。
     *
     * @param id 渠道账号 ID
     * @return 受影响行数；账号不存在或已删除返回 0
     */
    @Update("UPDATE ai_channel_account SET sort = sort WHERE id = #{id} AND is_deleted = 0")
    int lockById(@Param("id") Long id);
}
