package com.dayixia.ai.modelconfig.api.enums;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 模态存储串编解码与文本判定测试（对应测试计划 TC-011、TC-115 ~ TC-117）。
 */
class ModalityTest {

    @Test
    void toStorageDeduplicatesAndKeepsEnumOrder() {
        String storage = Modality.toStorage(List.of(Modality.IMAGE, Modality.TEXT, Modality.IMAGE));

        assertThat(storage).isEqualTo("TEXT,IMAGE");
    }

    @Test
    void toStorageSupportsAllModalities() {
        String storage = Modality.toStorage(List.of(Modality.VIDEO, Modality.AUDIO, Modality.IMAGE, Modality.TEXT));

        assertThat(storage).isEqualTo("TEXT,IMAGE,AUDIO,VIDEO");
    }

    @Test
    void toStorageRejectsEmptyList() {
        assertThatThrownBy(() -> Modality.toStorage(List.of()))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        assertThatThrownBy(() -> Modality.toStorage(null))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void fromStorageSkipsUnknownValues() {
        assertThat(Modality.fromStorage("TEXT,UNKNOWN,IMAGE")).containsExactly(Modality.TEXT, Modality.IMAGE);
    }

    @Test
    void fromStorageHandlesBlankAndSpaces() {
        assertThat(Modality.fromStorage(null)).isEmpty();
        assertThat(Modality.fromStorage(" ")).isEmpty();
        assertThat(Modality.fromStorage(" TEXT , IMAGE ")).containsExactly(Modality.TEXT, Modality.IMAGE);
    }

    @Test
    void containsTextDetectsTextOutput() {
        assertThat(Modality.containsText("TEXT,IMAGE")).isTrue();
        assertThat(Modality.containsText("IMAGE")).isFalse();
        assertThat(Modality.containsText("")).isFalse();
    }
}
