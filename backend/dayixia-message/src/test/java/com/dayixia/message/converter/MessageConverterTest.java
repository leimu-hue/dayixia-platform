package com.dayixia.message.converter;

import com.dayixia.message.api.enums.MessageChannel;
import com.dayixia.message.api.model.MessageVO;
import com.dayixia.message.entity.SysMessage;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class MessageConverterTest {

    private final MessageConverter converter = new MessageConverter();

    @Test
    void toVO_unreadSentinelMapsToFalse() {
        SysMessage message = message();
        message.setReadTime(MessageConverter.UNREAD_TIME);

        MessageVO vo = converter.toVO(message);

        assertThat(vo.id()).isEqualTo(1L);
        assertThat(vo.channel()).isEqualTo("PLATFORM");
        assertThat(vo.bizType()).isEqualTo("USER_APPROVED");
        assertThat(vo.bizId()).isEqualTo(2L);
        assertThat(vo.read()).isFalse();
        assertThat(vo.createTime()).isEqualTo("2026-12-27 11:00:00");
    }

    @Test
    void toVO_readTimeAfterSentinelMapsToTrue() {
        SysMessage message = message();
        message.setReadTime(LocalDateTime.of(2026, 12, 27, 12, 0, 0));

        assertThat(converter.toVO(message).read()).isTrue();
    }

    @Test
    void toVO_null_returnsNull() {
        assertThat(converter.toVO(null)).isNull();
    }

    private SysMessage message() {
        SysMessage message = new SysMessage();
        message.setId(1L);
        message.setUserId(2L);
        message.setChannel(MessageChannel.PLATFORM);
        message.setBizType("USER_APPROVED");
        message.setBizId(2L);
        message.setTitle("标题");
        message.setContent("正文");
        message.setCreateTime(LocalDateTime.of(2026, 12, 27, 11, 0, 0));
        return message;
    }
}
