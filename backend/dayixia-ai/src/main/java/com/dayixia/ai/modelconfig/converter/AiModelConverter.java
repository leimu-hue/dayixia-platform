package com.dayixia.ai.modelconfig.converter;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.mapstruct.InjectionStrategy;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;
import org.mapstruct.ReportingPolicy;

import com.dayixia.ai.modelconfig.api.enums.Modality;
import com.dayixia.ai.modelconfig.api.model.ModelVO;
import com.dayixia.ai.modelconfig.entity.AiModel;
import com.dayixia.ai.modelconfig.impl.support.ExtParamsCodec;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.common.enums.YesNo;

/**
 * 模型实体与出参转换（MapStruct）。
 *
 * <p>模态存储串经 {@link Modality#fromStorage(String)} 转为列表；所属通道名由服务层批量查询后传入；
 * 状态与默认标记在实体中是枚举，出参仍按 API 文档返回库值与布尔。
 */
@Mapper(componentModel = "spring", uses = ExtParamsCodec.class,
        injectionStrategy = InjectionStrategy.CONSTRUCTOR, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface AiModelConverter {

    /** 出参时间格式：yyyy-MM-dd HH:mm:ss。 */
    DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /**
     * 实体转模型出参。
     *
     * @param model       模型实体
     * @param channelName 所属通道名称（服务层批量查询）
     * @return 模型出参
     */
    @Mapping(target = "channelName", source = "channelName")
    @Mapping(target = "inputModalities", source = "model.inputModalities", qualifiedByName = "parseModalities")
    @Mapping(target = "outputModalities", source = "model.outputModalities", qualifiedByName = "parseModalities")
    @Mapping(target = "extParams", source = "model.extParams")
    @Mapping(target = "defaultModel", source = "model.isDefault", qualifiedByName = "toBoolean")
    @Mapping(target = "status", source = "model.status", qualifiedByName = "statusCode")
    @Mapping(target = "createTime", source = "model.createTime", qualifiedByName = "formatTime")
    @Mapping(target = "updateTime", source = "model.updateTime", qualifiedByName = "formatTime")
    ModelVO toVO(AiModel model, String channelName);

    @Named("parseModalities")
    default List<Modality> parseModalities(String storage) {
        return Modality.fromStorage(storage);
    }

    @Named("toBoolean")
    default boolean toBoolean(YesNo flag) {
        return flag != null && flag.isYes();
    }

    @Named("statusCode")
    default Integer statusCode(EnabledStatus status) {
        return status == null ? null : status.code();
    }

    @Named("formatTime")
    default String formatTime(LocalDateTime time) {
        return time == null ? "" : TIME_FORMATTER.format(time);
    }
}
