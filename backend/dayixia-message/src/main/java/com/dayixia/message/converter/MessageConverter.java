package com.dayixia.message.converter;

import com.dayixia.common.mapping.MappingSupport;
import com.dayixia.message.api.model.MessageVO;
import com.dayixia.message.entity.SysMessage;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 消息实体转出参对象。
 *
 * <p>时间格式化复用 {@link MappingSupport} 的统一口径，后续转换器可直接继承复用。
 */
@Component
public class MessageConverter implements MappingSupport {

    /**
     * 未读时间哨兵：与表默认值一致。
     */
    public static final LocalDateTime UNREAD_TIME = LocalDateTime.of(1970, 1, 1, 0, 0, 0);

    /**
     * 实体转出参对象。
     *
     * @param message 消息实体
     * @return 出参对象；入参为 null 返回 null
     */
    public MessageVO toVO(SysMessage message) {
        if (message == null) {
            return null;
        }
        boolean read = message.getReadTime() != null && !UNREAD_TIME.equals(message.getReadTime());
        return new MessageVO(
                message.getId(),
                message.getChannel() == null ? null : message.getChannel().code(),
                message.getBizType(),
                message.getBizId(),
                message.getTitle(),
                message.getContent(),
                read,
                formatTime(message.getCreateTime()));
    }
}
