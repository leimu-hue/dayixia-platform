package com.dayixia.ai.skill.importer;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;

/**
 * 技能包内相对路径规则。
 *
 * <p>统一使用 {@code /} 分隔，禁止绝对路径、{@code ..}、反斜杠、盘符、空段与 {@code .} 段；
 * 长度不超过 255，层级不超过 5。校验不通过一律按技能包不合法拒绝。
 */
public final class SkillPaths {

    /**
     * 相对路径长度上限。
     */
    public static final int MAX_PATH_LENGTH = 255;

    /**
     * 相对路径层级上限。
     */
    public static final int MAX_PATH_DEPTH = 5;

    private SkillPaths() {
    }

    /**
     * 规范化请求中的子路径：去首尾 {@code /} 与空白，空串表示技能包根。
     *
     * @param path 请求参数中的 path，可为 null
     * @return 规范化后的相对路径；null 或空白返回空串
     * @throws BusinessException 路径不合法
     */
    public static String normalizeRelative(String path) {
        if (path == null || path.isBlank()) {
            return "";
        }
        String trimmed = path.trim();
        while (trimmed.startsWith("/")) {
            trimmed = trimmed.substring(1);
        }
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        if (trimmed.isEmpty()) {
            return "";
        }
        requireValid(trimmed);
        return trimmed;
    }

    /**
     * 校验相对路径合法性。
     *
     * @param path 相对路径
     * @throws BusinessException 路径不合法
     */
    public static void requireValid(String path) {
        requireSafe(path);
        if (path.split("/", -1).length > MAX_PATH_DEPTH) {
            throw invalid(path);
        }
    }

    /**
     * 条目级路径校验：只检查穿越、反斜杠、盘符、绝对路径、空段与长度，不限制层级。
     *
     * <p>层级不在这里判断：GitHub zipball 自带一层仓库目录，整仓包内还可能含有与技能无关的深层
     * 测试资源，前置校验会让整包被拒。层级只约束最终保留的技能资源。
     *
     * @param path 压缩包条目路径
     * @throws BusinessException 路径不合法
     */
    public static void requireSafe(String path) {
        if (path == null || path.isBlank() || path.length() > MAX_PATH_LENGTH) {
            throw invalid(path);
        }
        if (path.indexOf('\\') >= 0 || path.indexOf(':') >= 0 || path.startsWith("/")) {
            throw invalid(path);
        }
        for (String segment : path.split("/", -1)) {
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)) {
                throw invalid(path);
            }
        }
    }

    /**
     * 清洗外部文件名：只取 basename，去掉路径分隔与控制字符，截断到 255 字符。
     *
     * <p>结果只用于展示与单文件来源命名校验，不参与任何目录拼接。
     *
     * @param filename 原始文件名，可为 null
     * @return 清洗后的文件名；无法提取时返回空串
     */
    public static String sanitizeFileName(String filename) {
        if (filename == null) {
            return "";
        }
        String name = fileNameOf(filename.trim());
        StringBuilder cleaned = new StringBuilder(name.length());
        for (int index = 0; index < name.length(); index++) {
            char current = name.charAt(index);
            if (!Character.isISOControl(current)) {
                cleaned.append(current);
            }
        }
        String result = cleaned.toString().trim();
        return result.length() > MAX_PATH_LENGTH ? result.substring(0, MAX_PATH_LENGTH) : result;
    }

    /**
     * 解析文件所在目录的相对路径。
     *
     * @param path 文件相对路径
     * @return 父目录相对路径；根目录返回空串
     */
    public static String parentOf(String path) {
        int index = path.lastIndexOf('/');
        return index < 0 ? "" : path.substring(0, index);
    }

    /**
     * 解析路径最后一段。
     *
     * @param path 相对路径
     * @return 文件名
     */
    public static String fileNameOf(String path) {
        int index = path.lastIndexOf('/');
        return index < 0 ? path : path.substring(index + 1);
    }

    /**
     * 拼接父目录与文件名。
     *
     * @param parent 父目录，可为空串
     * @param name   文件名
     * @return 拼接后的相对路径
     */
    public static String resolve(String parent, String name) {
        return parent == null || parent.isEmpty() ? name : parent + "/" + name;
    }

    private static BusinessException invalid(String path) {
        return new BusinessException(ErrorCode.SKILL_PACKAGE_INVALID, "path: " + (path == null ? "" : path));
    }
}
