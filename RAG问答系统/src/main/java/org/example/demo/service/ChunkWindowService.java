package org.example.demo.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.demo.config.RagProperties;
import org.example.demo.mapper.ChunkSearchMapper;
import org.example.demo.mapper.DocumentParentMapper;
import org.example.demo.vo.ChunkHit;
import org.example.demo.vo.ParentHit;
import org.example.demo.vo.SourceVO;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 上下文扩展：把命中的子块替换成它所属的父块正文。
 * <p>
 * 解决的问题是「答案被切在块边界上」：分块上限 400 字，一份《学生证补办流程》常被切成
 * 「受理条件」「所需材料」「办理地点」三块，向量检索只命中「所需材料」那一块，
 * 模型就只能答出材料、答不出地点——用户看到的就是「回答不完整」，而知识库里其实有。
 * <p>
 * 反过来把块切得更小并不解决问题，只会让单块更缺背景；正确的做法是「小块检索、大窗生成」：
 * 用 400 字的块保证向量精度，再把整章拼回去保证语义完整。
 * <p>
 * 优先取父块（document_parents）。父块为空时退回旧的「按 id 取前后相邻块」方案——
 * 那个方案有两个毛病：一是只带一块，章节稍长就还是缺；二是它不认识章节边界，
 * 命中「第五章」最后一块时会把「第六章」开头拼进来，并且剥掉第六章的前缀，
 * 最后模型看到的是一段冒充第五章、实际属于第六章的正文。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChunkWindowService {

    /**
     * 分块时加在正文前的「【文档 · 章节】」前缀
     */
    private static final Pattern CONTEXT_PREFIX = Pattern.compile("^【([^】]*)】\\s*\\n?");

    private final ChunkSearchMapper chunkSearchMapper;

    private final DocumentParentMapper documentParentMapper;

    private final RagProperties properties;

    /**
     * 就地扩展来源内容。
     *
     * @param sources 已按得分排序、同一文档只保留一块的来源列表
     */
    public void expand(List<SourceVO> sources) {
        RagProperties.Window config = properties.getWindow();
        if (!config.isEnabled() || sources == null || sources.isEmpty()) {
            return;
        }

        Map<Long, ParentHit> parents;
        try {
            parents = config.isParentEnabled() ? loadParents(sources) : Map.of();
        } catch (Exception e) {
            // 父块表缺失或查询异常时不能让整轮问答失败：退回相邻块方案，
            // 上下文会窄一些，但答案照常出。
            log.warn("父块查询失败，本次退回相邻块扩展：{}", e.getMessage());
            parents = Map.of();
        }

        // 已被其它来源选中的块不再拼进来：同一段话出现两次会诱导模型重复引用同一个编号
        Set<Long> claimed = new HashSet<>();
        Set<Long> usedParents = new HashSet<>();
        for (SourceVO source : sources) {
            if (source.getChunkId() != null) {
                claimed.add(source.getChunkId());
            }
        }

        int byParent = 0;
        int byNeighbor = 0;
        for (SourceVO source : sources) {
            if (source.getChunkId() == null || source.getDocumentId() == null) {
                continue;
            }
            try {
                ParentHit parent = parents.get(source.getChunkId());
                if (parent != null && applyParent(source, parent, usedParents, config)) {
                    byParent++;
                    continue;
                }
                if (expandOne(source, claimed, config)) {
                    byNeighbor++;
                }
            } catch (Exception e) {
                log.warn("上下文扩展失败，来源保留命中原样：chunkId={}", source.getChunkId(), e);
            }
        }
        if (byParent + byNeighbor > 0) {
            log.info("上下文扩展：父块 {} 条，相邻块兜底 {} 条", byParent, byNeighbor);
        }
    }

    /**
     * 一次查出所有命中块对应的父块，避免逐条查询。
     */
    private Map<Long, ParentHit> loadParents(List<SourceVO> sources) {
        List<Long> ids = sources.stream()
                .map(SourceVO::getChunkId)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, ParentHit> byChunk = new LinkedHashMap<>();
        for (ParentHit hit : documentParentMapper.findParentsByChunkIds(ids)) {
            byChunk.put(hit.getChunkId(), hit);
        }
        return byChunk;
    }

    /**
     * 用父块正文替换子块正文；父块超预算时就围绕命中句裁剪，保证命中内容一定在窗口里。
     *
     * @return 是否真的替换了
     */
    private boolean applyParent(SourceVO source, ParentHit parent,
                                Set<Long> usedParents, RagProperties.Window config) {
        String body = parent.getContent();
        if (body == null || body.isBlank()) {
            return false;
        }
        // 同一个父块不重复注入：两段一样的正文既浪费预算，也会诱导模型重复引用
        if (!usedParents.add(parent.getParentId())) {
            return false;
        }

        int max = Math.max(config.getMaxChars(), config.getMinChars());
        if (body.length() > max) {
            body = cropAround(source, body, max);
        }

        source.setContent(body);
        source.setParentId(parent.getParentId());
        source.setChapter(parent.getChapter());
        source.setExpanded(Boolean.TRUE);
        return true;
    }

    /**
     * 父块超过上限时，以命中句为中心取一窗，两端加省略标记。
     * <p>
     * 不能简单截头：命中句常出现在章节末尾（「办理地点」写在最后一条），
     * 从头截会把唯一有用的那句切掉，等于白扩展。
     * <p>
     * 取完窗后把命中句在窗内的偏移写回 {@code source.hitOffset}：后续按名次预算
     * 二次截断（RagServiceImpl.truncate）要以它为中心，否则两次截断叠加——
     * 这里把命中句放到窗口中间、那里切掉的恰好是中间——命中句会被切丢。
     */
    private String cropAround(SourceVO source, String body, int max) {
        String core = stripPrefix(source.getContent() == null ? "" : source.getContent()).trim();
        int idx = core.isEmpty() ? -1 : body.indexOf(core);
        if (idx < 0) {
            // 找不到命中句原文（父块正文可能经过规范化），退化截头，无法提供偏移
            return body.substring(0, max) + "……";
        }
        int slack = Math.max(0, max - core.length());
        int start = Math.max(0, idx - slack / 2);
        int end = Math.min(body.length(), start + max);
        start = Math.max(0, end - max);

        String window = body.substring(start, end);
        if (start > 0) {
            window = "……" + window;
        }
        if (end < body.length()) {
            window = window + "……";
        }
        // "……" 占 2 个字符，命中句偏移要算上它
        source.setHitOffset(idx - start + (start > 0 ? 2 : 0));
        return window;
    }

    /**
     * 旧方案：按 id 取前后相邻块。父块缺失时的兜底，保证迁移没覆盖到的文档仍有上下文。
     *
     * @return 是否真的拼进了额外内容
     */
    private boolean expandOne(SourceVO source, Set<Long> claimed, RagProperties.Window config) {
        long center = source.getChunkId();
        List<ChunkHit> rows = chunkSearchMapper.selectWindow(
                source.getDocumentId(),
                center - Math.max(config.getBefore(), 0),
                center + Math.max(config.getAfter(), 0));
        if (rows == null || rows.size() <= 1) {
            return false;
        }

        List<ChunkHit> before = new ArrayList<>();
        List<ChunkHit> after = new ArrayList<>();
        for (ChunkHit row : rows) {
            if (row.getId() == null || row.getId().equals(center)) {
                continue;
            }
            // 只取同文档同批次的块；其它来源已认领的块跳过
            if (claimed.contains(row.getId())) {
                continue;
            }
            if (row.getId() < center) {
                before.add(row);
            } else {
                after.add(row);
            }
        }
        if (before.isEmpty() && after.isEmpty()) {
            return false;
        }

        String self = source.getContent() == null ? "" : source.getContent();
        String prefix = prefixOf(self);
        String core = stripPrefix(self);

        // 先拼近的（紧邻块），再拼远的；超出预算时优先丢最远的那一块
        StringBuilder buffer = new StringBuilder(core);
        int added = 0;
        while (true) {
            String candidate = null;
            if (!before.isEmpty()) {
                candidate = stripPrefix(before.get(before.size() - 1).getContent());
            } else if (!after.isEmpty()) {
                candidate = stripPrefix(after.get(0).getContent());
            }
            if (candidate == null || candidate.isBlank()) {
                break;
            }

            int next = buffer.length() + candidate.length() + 1;
            if (next > config.getMaxChars()) {
                break;
            }
            if (!before.isEmpty()) {
                ChunkHit row = before.remove(before.size() - 1);
                buffer.insert(0, candidate + "\n");
                claimed.add(row.getId());
            } else {
                ChunkHit row = after.remove(0);
                buffer.append("\n").append(candidate);
                claimed.add(row.getId());
            }
            added++;
        }

        if (added == 0) {
            return false;
        }
        // 扩展后重新挂上原有的「文档 · 章节」前缀，让模型知道整窗出自哪一章
        String merged = prefix.isEmpty() ? buffer.toString() : prefix + "\n" + buffer;
        source.setContent(merged);
        source.setExpanded(Boolean.TRUE);
        return true;
    }

    private String prefixOf(String content) {
        Matcher matcher = CONTEXT_PREFIX.matcher(content);
        return matcher.find() ? matcher.group() : "";
    }

    private String stripPrefix(String content) {
        if (content == null) {
            return "";
        }
        return CONTEXT_PREFIX.matcher(content).replaceFirst("");
    }
}
