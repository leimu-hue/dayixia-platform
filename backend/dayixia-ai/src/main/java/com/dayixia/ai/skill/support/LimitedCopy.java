package com.dayixia.ai.skill.support;

import com.dayixia.ai.support.archive.enums.Kind;
import com.dayixia.ai.support.archive.exception.ArchiveException;
import com.dayixia.ai.support.archive.util.ArchiveStreams;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * 带大小上限的流式拷贝：来源不同（上传 / 远程下载）但落盘规则一致。
 *
 * <p>累计写入超过上限立即抛 {@link ErrorCode#FILE_SIZE_EXCEEDED}，不再继续读取来源；
 * 缓冲区固定大小，不把内容整体读入内存。
 */
public final class LimitedCopy {

    private LimitedCopy() {
    }

    /**
     * 拷贝输入流到输出流，累计字节数超过上限即失败。
     *
     * @param input  来源流
     * @param output 目标流
     * @param limit  允许的最大字节数
     * @return 实际拷贝的字节数
     * @throws IOException       读写失败
     * @throws BusinessException 超过上限
     */
    public static long copy(InputStream input, OutputStream output, long limit) throws IOException {
        try {
            return ArchiveStreams.copyLimited(input, output, limit);
        } catch (ArchiveException e) {
            if (e.kind() == Kind.TOO_LARGE) {
                throw new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED, e);
            }
            throw e;
        }
    }
}
