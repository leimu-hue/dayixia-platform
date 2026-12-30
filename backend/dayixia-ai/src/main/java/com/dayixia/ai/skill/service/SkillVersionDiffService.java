package com.dayixia.ai.skill.service;

import com.dayixia.ai.skill.api.model.SkillVersionResourceChangeVO;
import com.dayixia.ai.skill.domain.SkillEntryDiff;
import com.dayixia.ai.skill.entity.AiSkillFile;
import com.github.difflib.DiffUtils;
import com.github.difflib.UnifiedDiffUtils;
import com.github.difflib.patch.Patch;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 计算技能版本的入口正文与资源文件差异。
 */
@Service
public class SkillVersionDiffService {

    private static final int MAX_DIFF_BYTES = 64 * 1024;
    private static final int CONTEXT_LINES = 3;

    private static Map<String, AiSkillFile> byPath(List<AiSkillFile> files) {
        Map<String, AiSkillFile> result = new TreeMap<>();
        files.forEach(file -> result.put(file.getPath(), file));
        return result;
    }

    private static int utf8PrefixLength(byte[] bytes, int limit) {
        int end = Math.min(bytes.length, limit);
        while (end > 0 && end < bytes.length && (bytes[end] & 0b1100_0000) == 0b1000_0000) {
            end--;
        }
        return end;
    }

    /**
     * 生成入口正文的统一差异文本；差异过大时截断输出。
     *
     * @param baseEntry   基准版本正文
     * @param targetEntry 目标版本正文
     * @return 差异文本及变化、截断状态
     */
    public SkillEntryDiff diffEntry(String baseEntry, String targetEntry) {
        if (baseEntry.equals(targetEntry)) {
            return new SkillEntryDiff(false, "", false);
        }
        List<String> base = List.of(baseEntry.split("\n", -1));
        List<String> target = List.of(targetEntry.split("\n", -1));
        Patch<String> patch = DiffUtils.diff(base, target);
        String diff = String.join("\n",
                UnifiedDiffUtils.generateUnifiedDiff("base", "target", base, patch, CONTEXT_LINES));
        byte[] bytes = diff.getBytes(StandardCharsets.UTF_8);
        if (bytes.length <= MAX_DIFF_BYTES) {
            return new SkillEntryDiff(true, diff, false);
        }
        int end = utf8PrefixLength(bytes, MAX_DIFF_BYTES - 32);
        String truncated = new String(bytes, 0, end, StandardCharsets.UTF_8) + "\n... diff truncated ...";
        return new SkillEntryDiff(true, truncated, true);
    }

    /**
     * 按相对路径比较两个版本的资源文件。
     *
     * @param baseFiles   基准版本文件
     * @param targetFiles 目标版本文件
     * @return 按路径排序的新增、修改和删除项
     */
    public List<SkillVersionResourceChangeVO> diffResources(List<AiSkillFile> baseFiles,
                                                            List<AiSkillFile> targetFiles) {
        Map<String, AiSkillFile> base = byPath(baseFiles);
        Map<String, AiSkillFile> target = byPath(targetFiles);
        TreeMap<String, SkillVersionResourceChangeVO> changes = new TreeMap<>();
        base.forEach((path, file) -> {
            AiSkillFile targetFile = target.get(path);
            if (targetFile == null) {
                changes.put(path, new SkillVersionResourceChangeVO(path, "REMOVED", file.getSize(), 0));
            } else if (!file.getSha256().equals(targetFile.getSha256()) || !file.getSize().equals(targetFile.getSize())) {
                changes.put(path, new SkillVersionResourceChangeVO(path, "MODIFIED",
                        file.getSize(), targetFile.getSize()));
            }
        });
        target.forEach((path, file) -> {
            if (!base.containsKey(path)) {
                changes.put(path, new SkillVersionResourceChangeVO(path, "ADDED", 0, file.getSize()));
            }
        });
        return List.copyOf(changes.values());
    }
}
