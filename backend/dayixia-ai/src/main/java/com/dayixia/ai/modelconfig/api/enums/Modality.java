package com.dayixia.ai.modelconfig.api.enums;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/**
 * 模型模态。
 *
 * <p>数据库以逗号分隔字符串存储；写入前去重并按枚举声明顺序排列，保证同一组模态只有一种存储形态。
 */
public enum Modality {

    /**
     * 文本。
     */
    TEXT,
    /**
     * 图片。
     */
    IMAGE,
    /**
     * 音频。
     */
    AUDIO,
    /**
     * 视频。
     */
    VIDEO;

    private static final String SEPARATOR = ",";

    /**
     * 把模态列表规范化为存储字符串。
     *
     * @param modalities 模态列表
     * @return 去重、按枚举声明顺序排列的逗号分隔串
     * @throws BusinessException 列表为空或全部为 null
     */
    public static String toStorage(List<Modality> modalities) {
        if (modalities == null || modalities.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "modalities");
        }
        EnumSet<Modality> distinct = EnumSet.noneOf(Modality.class);
        for (Modality modality : modalities) {
            if (modality != null) {
                distinct.add(modality);
            }
        }
        if (distinct.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "modalities");
        }
        List<String> names = new ArrayList<>(distinct.size());
        for (Modality modality : distinct) {
            names.add(modality.name());
        }
        return String.join(SEPARATOR, names);
    }

    /**
     * 解析存储字符串。
     *
     * <p>空白返回空列表；未知取值（历史脏数据）跳过，不抛异常。
     *
     * @param storage 逗号分隔的存储串
     * @return 模态列表，顺序与存储串一致
     */
    public static List<Modality> fromStorage(String storage) {
        if (storage == null || storage.isBlank()) {
            return List.of();
        }
        List<Modality> modalities = new ArrayList<>();
        for (String item : storage.split(SEPARATOR)) {
            String name = item.trim();
            if (name.isEmpty()) {
                continue;
            }
            Modality modality = parseOrNull(name);
            if (modality != null && !modalities.contains(modality)) {
                modalities.add(modality);
            }
        }
        return List.copyOf(modalities);
    }

    /**
     * 按名称查找模态；未知取值返回 null（历史脏数据按“已知项”过滤，避免整条记录不可读）。
     */
    private static Modality parseOrNull(String name) {
        for (Modality modality : values()) {
            if (modality.name().equals(name)) {
                return modality;
            }
        }
        return null;
    }

    /**
     * 判断存储串是否包含文本模态。
     *
     * @param storage 逗号分隔的存储串
     * @return 包含 TEXT 返回 true
     */
    public static boolean containsText(String storage) {
        return fromStorage(storage).contains(TEXT);
    }
}
