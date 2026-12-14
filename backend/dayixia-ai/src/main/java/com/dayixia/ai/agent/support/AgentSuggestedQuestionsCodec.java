package com.dayixia.ai.agent.support;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;

/**
 * 推荐问题 JSON 编解码。
 *
 * <p>写入最多 6 条、每条 trim 后不超过 200 字符；读取遇到空白或脏数据返回空列表并记 WARN，
 * 不因历史数据阻断详情与运行时解析。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AgentSuggestedQuestionsCodec {

    private static final int MAX_QUESTIONS = 6;
    private static final int MAX_LENGTH = 200;
    private static final TypeReference<List<Object>> LIST_TYPE = new TypeReference<>() {
    };

    private final ObjectMapper objectMapper;

    /**
     * 规范化为紧凑 JSON 数组。
     *
     * @param questions 推荐问题，可为 null
     * @return 紧凑 JSON 数组；null 或空列表返回 {@code []}
     * @throws BusinessException 条数或长度超限
     */
    public String normalize(List<String> questions) {
        if (questions == null || questions.isEmpty()) {
            return "[]";
        }
        if (questions.size() > MAX_QUESTIONS) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "suggestedQuestions");
        }
        List<String> normalized = new ArrayList<>(questions.size());
        for (String question : questions) {
            String text = question == null ? "" : question.trim();
            if (text.length() > MAX_LENGTH) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "suggestedQuestions");
            }
            normalized.add(text);
        }
        try {
            return objectMapper.writeValueAsString(normalized);
        } catch (JacksonException e) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, e, "suggestedQuestions");
        }
    }

    /**
     * 解码推荐问题。
     *
     * @param json 库内 JSON 文本
     * @return 推荐问题列表；空白、非数组或解析失败返回空列表
     */
    public List<String> decode(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<Object> parsed = objectMapper.readValue(json, LIST_TYPE);
            if (parsed == null) {
                return List.of();
            }
            List<String> questions = new ArrayList<>(parsed.size());
            for (Object item : parsed) {
                if (item instanceof String text) {
                    questions.add(text);
                }
            }
            return List.copyOf(questions);
        } catch (JacksonException e) {
            log.warn("Failed to decode agent suggested questions length={}", json.length());
            return List.of();
        }
    }
}
