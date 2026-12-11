package com.dayixia.ai.channel.converter;

import com.dayixia.ai.channel.api.model.BoundAgentSummary;
import com.dayixia.ai.channel.api.model.ChannelAccountVO;
import com.dayixia.ai.channel.api.model.ChannelTypeDescriptor;
import com.dayixia.ai.channel.entity.AiChannelAccount;
import com.dayixia.ai.channel.api.enums.ChannelType;
import com.dayixia.common.enums.EnabledStatus;
import org.mapstruct.InjectionStrategy;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;
import org.mapstruct.ReportingPolicy;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/**
 * 渠道账号实体与出参转换（MapStruct）。
 *
 * <p>凭证配置标记、扩展参数与绑定摘要由服务层计算后传入；转换器不读数据库、不解密凭证。
 */
@Mapper(componentModel = "spring", injectionStrategy = InjectionStrategy.CONSTRUCTOR,
        unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface ChannelAccountConverter {

    /**
     * 出参时间格式：yyyy-MM-dd HH:mm:ss。
     */
    DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /**
     * 实体转渠道账号出参。
     *
     * @param account              渠道账号实体
     * @param descriptor           渠道类型描述符
     * @param credentialConfigured 是否已配置凭证
     * @param extParams            扩展参数
     * @param bound                是否被智能体绑定
     * @param boundAgent           绑定智能体摘要，可为 null
     * @return 渠道账号出参
     */
    @Mapping(target = "displayName", source = "account.displayName")
    @Mapping(target = "channelType", source = "account.channelType", qualifiedByName = "channelTypeCode")
    @Mapping(target = "status", source = "account.status", qualifiedByName = "statusCode")
    @Mapping(target = "createTime", source = "account.createTime", qualifiedByName = "formatTime")
    @Mapping(target = "updateTime", source = "account.updateTime", qualifiedByName = "formatTime")
    @Mapping(target = "builtIn", source = "descriptor.builtIn")
    @Mapping(target = "manageable", source = "descriptor.manageable")
    @Mapping(target = "credentialConfigured", source = "credentialConfigured")
    @Mapping(target = "extParams", source = "extParams")
    @Mapping(target = "bound", source = "bound")
    @Mapping(target = "boundAgentId", source = "boundAgent.agentId")
    @Mapping(target = "boundAgentName", source = "boundAgent.agentName")
    ChannelAccountVO toVO(AiChannelAccount account, ChannelTypeDescriptor descriptor,
                          boolean credentialConfigured, Map<String, Object> extParams,
                          boolean bound, BoundAgentSummary boundAgent);

    @Named("formatTime")
    default String formatTime(LocalDateTime time) {
        return time == null ? "" : TIME_FORMATTER.format(time);
    }

    @Named("statusCode")
    default Integer statusCode(EnabledStatus status) {
        return status == null ? null : status.code();
    }

    @Named("channelTypeCode")
    default String channelTypeCode(ChannelType type) {
        return type == null ? null : type.code();
    }
}
