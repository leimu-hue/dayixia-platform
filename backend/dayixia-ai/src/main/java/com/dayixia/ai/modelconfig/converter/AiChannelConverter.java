package com.dayixia.ai.modelconfig.converter;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import org.mapstruct.InjectionStrategy;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;
import org.mapstruct.ReportingPolicy;

import com.dayixia.ai.modelconfig.api.model.ChannelVO;
import com.dayixia.ai.modelconfig.entity.AiChannel;
import com.dayixia.ai.modelconfig.impl.support.ExtParamsCodec;

/**
 * 接入通道实体与出参转换（MapStruct）。
 *
 * <p>脱敏密钥、是否已配置与模型数量由服务层计算后传入，转换器不持有加密组件；
 * 扩展参数经 {@link ExtParamsCodec} 解析为对象，解析失败按空对象返回。
 */
@Mapper(componentModel = "spring", uses = ExtParamsCodec.class,
        injectionStrategy = InjectionStrategy.CONSTRUCTOR, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface AiChannelConverter {

    /** 出参时间格式：yyyy-MM-dd HH:mm:ss。 */
    DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /**
     * 实体转通道出参。
     *
     * @param channel          通道实体
     * @param apiKeyMasked     脱敏密钥（服务层计算）
     * @param apiKeyConfigured 是否已配置密钥（服务层计算）
     * @param modelCount       通道下未删除模型数量（服务层计算）
     * @return 通道出参
     */
    @Mapping(target = "apiKeyMasked", source = "apiKeyMasked")
    @Mapping(target = "apiKeyConfigured", source = "apiKeyConfigured")
    @Mapping(target = "modelCount", source = "modelCount")
    @Mapping(target = "extParams", source = "channel.extParams")
    @Mapping(target = "protocol", source = "channel.protocol")
    @Mapping(target = "createTime", source = "channel.createTime", qualifiedByName = "formatTime")
    @Mapping(target = "updateTime", source = "channel.updateTime", qualifiedByName = "formatTime")
    ChannelVO toVO(AiChannel channel, String apiKeyMasked, boolean apiKeyConfigured, int modelCount);

    @Named("formatTime")
    default String formatTime(LocalDateTime time) {
        return time == null ? "" : TIME_FORMATTER.format(time);
    }
}
