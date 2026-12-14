package com.dayixia.common.mapping;

import com.dayixia.common.enums.EnabledStatus;
import org.mapstruct.Named;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 出参转换的公共口径：时间格式与枚举库值输出。
 *
 * <p>各模块的 MapStruct 转换器继承本接口即可复用，不再各自声明同名的
 * {@code TIME_FORMATTER}、{@code formatTime}、{@code statusCode}。
 * MapStruct 会在生成实现类时识别继承来的默认方法与 {@link Named} 限定名。
 */
public interface MappingSupport {

    /**
     * 出参时间格式：yyyy-MM-dd HH:mm:ss。
     */
    DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /**
     * 时间转出参文本，null 输出空串。
     *
     * @param time 时间
     * @return 格式化文本
     */
    @Named("formatTime")
    default String formatTime(LocalDateTime time) {
        return time == null ? "" : TIME_FORMATTER.format(time);
    }

    /**
     * 状态枚举转库值，null 输出 null。
     *
     * @param status 状态
     * @return 库值（1 / 0）
     */
    @Named("statusCode")
    default Integer statusCode(EnabledStatus status) {
        return status == null ? null : status.code();
    }
}
