package com.dayixia.ai.support.archive.util;

import com.dayixia.ai.support.archive.enums.Kind;
import com.dayixia.ai.support.archive.exception.ArchiveException;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PushbackInputStream;

/**
 * 提供有大小限制的归档流复制及 ZIP 格式识别操作。
 */
public final class ArchiveStreams {

    private static final int BUFFER_SIZE = 8 * 1024;
    private static final byte[] ZIP_MAGIC = {0x50, 0x4b, 0x03, 0x04};

    private ArchiveStreams() {
    }

    /**
     * 将输入流复制到输出流，并限制复制的最大字节数。
     *
     * @param input  输入流
     * @param output 输出流
     * @param limit  最大字节数
     * @return 实际复制的字节数
     * @throws IOException 流读取或写入失败时抛出
     */
    public static long copyLimited(InputStream input, OutputStream output, long limit) throws IOException {
        return copyLimited(input, output, limit, 0);
    }

    /**
     * 在字节数和截止时间限制内复制输入流。
     *
     * @param input         输入流
     * @param output        输出流
     * @param limit         最大字节数
     * @param deadlineNanos 单调时钟截止时间；非正数表示不限制时间
     * @return 实际复制的字节数
     * @throws IOException      流读取或写入失败时抛出
     * @throws ArchiveException 超出大小或时间限制时抛出
     */
    public static long copyLimited(InputStream input, OutputStream output, long limit, long deadlineNanos)
            throws IOException {
        byte[] buffer = new byte[BUFFER_SIZE];
        long total = 0;
        int read;
        while ((read = input.read(buffer)) != -1) {
            if (deadlineNanos > 0 && System.nanoTime() > deadlineNanos) {
                throw new ArchiveException(Kind.TIMEOUT, "archive download timed out");
            }
            if (read == 0) {
                continue;
            }
            total += read;
            if (total > limit) {
                throw new ArchiveException(Kind.TOO_LARGE, "archive byte limit exceeded");
            }
            output.write(buffer, 0, read);
        }
        return total;
    }

    /**
     * 检查输入流是否以 ZIP 本地文件头开始，并恢复已读取字节。
     *
     * @param input 可回退的输入流
     * @return 是 ZIP 格式时返回 true
     * @throws IOException 流读取或回退失败时抛出
     */
    public static boolean isZip(PushbackInputStream input) throws IOException {
        byte[] header = input.readNBytes(ZIP_MAGIC.length);
        input.unread(header);
        if (header.length != ZIP_MAGIC.length) {
            return false;
        }
        for (int i = 0; i < ZIP_MAGIC.length; i++) {
            if (header[i] != ZIP_MAGIC[i]) {
                return false;
            }
        }
        return true;
    }
}
