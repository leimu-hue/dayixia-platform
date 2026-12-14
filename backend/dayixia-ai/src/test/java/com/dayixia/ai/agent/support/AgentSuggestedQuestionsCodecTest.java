package com.dayixia.ai.agent.support;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 推荐问题编解码测试（对应测试计划 2.13）：条数、长度与脏数据兜底。
 */
class AgentSuggestedQuestionsCodecTest {

    private AgentSuggestedQuestionsCodec codec;

    @BeforeEach
    void setUp() {
        codec = new AgentSuggestedQuestionsCodec(JsonMapper.builder().build());
    }

    @Test
    void normalizeNullReturnsEmptyArray() {
        assertThat(codec.normalize(null)).isEqualTo("[]");
        assertThat(codec.normalize(List.of())).isEqualTo("[]");
    }

    @Test
    void normalizeTrimsAndRoundTrips() {
        String json = codec.normalize(List.of(" 帮我读取 README ", "搜索 TODO"));

        assertThat(json).isEqualTo("[\"帮我读取 README\",\"搜索 TODO\"]");
        assertThat(codec.decode(json)).containsExactly("帮我读取 README", "搜索 TODO");
    }

    @Test
    void normalizeRejectsTooManyQuestions() {
        List<String> questions = List.of("1", "2", "3", "4", "5", "6", "7");

        assertThatThrownBy(() -> codec.normalize(questions))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
    }

    @Test
    void normalizeRejectsOverlongQuestion() {
        String question = "a".repeat(201);

        assertThatThrownBy(() -> codec.normalize(List.of(question)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
    }

    @Test
    void decodeInvalidDataReturnsEmptyList() {
        assertThat(codec.decode(null)).isEmpty();
        assertThat(codec.decode("  ")).isEmpty();
        assertThat(codec.decode("{}")).isEmpty();
        assertThat(codec.decode("not json")).isEmpty();
    }

    @Test
    void decodeSkipsNonStringElements() {
        assertThat(codec.decode("[\"a\",1,true,\"b\"]")).containsExactly("a", "b");
    }
}
