package com.dayixia.ai.skill.support;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 限长拷贝：上传与远程下载共用的落盘规则。
 */
class LimitedCopyTest {

    @Test
    void copy_writesAllBytesWithinLimit() throws Exception {
        byte[] content = "skill-package".getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream target = new ByteArrayOutputStream();

        long copied = LimitedCopy.copy(new ByteArrayInputStream(content), target, content.length);

        assertThat(copied).isEqualTo(content.length);
        assertThat(target.toByteArray()).isEqualTo(content);
    }

    @Test
    void copy_exceedingLimitFailsWithoutWritingExtra() {
        byte[] content = "skill-package".getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream target = new ByteArrayOutputStream();

        assertThatThrownBy(() -> LimitedCopy.copy(new ByteArrayInputStream(content), target, content.length - 1L))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.FILE_SIZE_EXCEEDED));
        assertThat(target.size()).isLessThan(content.length);
    }
}
