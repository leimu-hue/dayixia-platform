package com.dayixia.ai.skill.support;

import com.dayixia.ai.modelconfig.support.ExtParamsCodec;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.mapstruct.Named;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 技能 frontmatter 元数据编解码。
 *
 * <p>形状规则复用 {@link ExtParamsCodec}，只把失败包装成 {@code SKILL_PACKAGE_INVALID}；
 * 解码失败返回空对象并记告警，脏数据不拖垮详情接口。
 */
@Component
@RequiredArgsConstructor
public class SkillMetadataCodec {

    private final ExtParamsCodec extParamsCodec;

    /**
     * 校验并序列化元数据。
     *
     * @param metadata frontmatter 的 metadata 节点，可为 null
     * @return 紧凑 JSON；null 返回 {}
     * @throws BusinessException 形状不合法（SKILL_PACKAGE_INVALID）
     */
    public String normalize(Map<String, Object> metadata) {
        try {
            return extParamsCodec.normalizeForSkillMetadata(metadata);
        } catch (BusinessException e) {
            throw new BusinessException(ErrorCode.SKILL_PACKAGE_INVALID, e, "metadata");
        }
    }

    /**
     * 解析库内元数据。
     *
     * @param json 库内 JSON 文本
     * @return 元数据对象；空白或解析失败返回空对象
     */
    @Named("skillMetadata")
    public Map<String, Object> decode(String json) {
        return extParamsCodec.decode(json);
    }
}
