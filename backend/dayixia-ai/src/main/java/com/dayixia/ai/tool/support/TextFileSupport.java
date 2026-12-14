package com.dayixia.ai.tool.support;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 文本文件支撑：UTF-8 严格解码、二进制判定、行切分与大小校验。
 */
public final class TextFileSupport {

    private static final int BINARY_SNIFF_BYTES = 8192;

    private TextFileSupport() {
    }

    /**
     * 读取文本文件并完成大小、二进制与 UTF-8 校验。
     *
     * @param path    文件路径（已由 workspace 校验）
     * @param maxSize 单文件上限（字节）
     * @return 文件文本
     * @throws BusinessException 文件不存在、是目录、超限、二进制或编码非法
     */
    public static String readText(Path path, long maxSize) {
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS) || Files.isDirectory(path)) {
            throw new BusinessException(ErrorCode.AGENT_TOOL_FILE_NOT_FOUND);
        }
        try {
            long size = Files.size(path);
            if (size > maxSize) {
                throw new BusinessException(ErrorCode.AGENT_TOOL_FILE_TOO_LARGE);
            }
            byte[] bytes = Files.readAllBytes(path);
            if (isBinary(bytes)) {
                throw new BusinessException(ErrorCode.AGENT_TOOL_BINARY_UNSUPPORTED);
            }
            return decodeUtf8(bytes);
        } catch (BusinessException e) {
            throw e;
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.AGENT_WORKSPACE_ERROR, e);
        }
    }

    /**
     * 严格 UTF-8 解码；非法字节序列按二进制文件处理。
     *
     * @param bytes 文件字节
     * @return 文本
     * @throws BusinessException 字节序列不是合法 UTF-8
     */
    public static String decodeUtf8(byte[] bytes) {
        CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        try {
            CharBuffer decoded = decoder.decode(ByteBuffer.wrap(bytes));
            return decoded.toString();
        } catch (CharacterCodingException e) {
            throw new BusinessException(ErrorCode.AGENT_TOOL_BINARY_UNSUPPORTED, e);
        }
    }

    /**
     * 前 8 KB 含 NUL 判定为二进制。
     *
     * @param bytes 文件字节
     * @return 二进制时为 true
     */
    public static boolean isBinary(byte[] bytes) {
        int limit = Math.min(bytes.length, BINARY_SNIFF_BYTES);
        for (int i = 0; i < limit; i++) {
            if (bytes[i] == 0) {
                return true;
            }
        }
        return false;
    }

    /**
     * 按 {@code \n} 切行并去掉行尾 {@code \r}。
     *
     * @param text 文件文本
     * @return 行列表；空文件返回空列表
     */
    public static List<String> lines(String text) {
        if (text.isEmpty()) {
            return List.of();
        }
        String[] raw = text.split("\n", -1);
        List<String> lines = new ArrayList<>(raw.length);
        for (String line : raw) {
            lines.add(line.endsWith("\r") ? line.substring(0, line.length() - 1) : line);
        }
        return lines;
    }

    /**
     * 统计子串出现次数（不重叠）。
     *
     * @param text   全文
     * @param target 子串
     * @return 出现次数
     */
    public static int countOccurrences(String text, String target) {
        if (target.isEmpty()) {
            return 0;
        }
        int count = 0;
        int index = text.indexOf(target);
        while (index >= 0) {
            count++;
            index = text.indexOf(target, index + target.length());
        }
        return count;
    }

    /**
     * UTF-8 字节数。
     *
     * @param text 文本
     * @return 字节数
     */
    public static int utf8Length(String text) {
        return text.getBytes(StandardCharsets.UTF_8).length;
    }
}
