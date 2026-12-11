package org.example.demo.util;

import org.example.demo.vo.ChunkHit;
import org.example.demo.vo.RetrievedChunk;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 检索链路的单条追踪工具。
 * <p>
 * 评测发现「有的 gold 文档在向量召回里排全库第 2 名，最终却没出现在 top5」，
 * 而只看最终结果无法判断它死在「融合 / 时效收敛 / 标题去重 / 重排 / 截断」的哪一步。
 * 所以在每个阶段结束时记录一次目标文档的名次。
 * <p>
 * 用 ThreadLocal 而不是把 trace 参数一路往下传：只有显式 begin 之后才记录，
 * 正常问答的开销就是几次 null 判断，不改任何检索逻辑。
 */
public final class RetrievalTrace {

    /**
     * 一个阶段的快照
     *
     * @param stage   阶段名
     * @param present 目标文档在本阶段是否还存在
     * @param rank    目标文档在本阶段的最高名次（1 起），不存在时为 0
     * @param size    本阶段条目数
     * @param blocks  目标文档在本阶段占了几条
     * @param detail  补充信息
     */
    public record Stage(String stage, boolean present, int rank, int size, int blocks, String detail) {
    }

    private record Target(Long docId, Long chunkId) {
    }

    private static final ThreadLocal<Target> TARGET = new ThreadLocal<>();
    private static final ThreadLocal<List<Stage>> STAGES = new ThreadLocal<>();
    private static final ThreadLocal<List<String>> NOTES = new ThreadLocal<>();

    private RetrievalTrace() {
    }

    public static void begin(Long docId, Long chunkId) {
        TARGET.set(new Target(docId, chunkId));
        STAGES.set(new ArrayList<>());
        NOTES.set(new ArrayList<>());
    }

    public static boolean active() {
        return TARGET.get() != null;
    }

    public static Long targetDocId() {
        Target target = TARGET.get();
        return target == null ? null : target.docId();
    }

    /**
     * 补充说明，不进阶段序列。时效收敛这类「阶段内部又分了好几族」的逻辑用它说明细节
     */
    public static void note(String text) {
        if (!active() || text == null) {
            return;
        }
        List<String> notes = NOTES.get();
        if (notes != null) {
            notes.add(text);
        }
    }

    public static List<String> notes() {
        List<String> notes = NOTES.get();
        return notes == null ? List.of() : List.copyOf(notes);
    }

    public static List<Stage> end() {
        List<Stage> stages = STAGES.get() == null ? List.of() : List.copyOf(STAGES.get());
        TARGET.remove();
        STAGES.remove();
        NOTES.remove();
        return stages;
    }

    public static void markHits(String stage, List<ChunkHit> hits) {
        if (!active()) {
            return;
        }
        List<Long> docs = new ArrayList<>(hits.size());
        List<Long> chunks = new ArrayList<>(hits.size());
        for (ChunkHit hit : hits) {
            docs.add(hit.getDocumentId());
            chunks.add(hit.getId());
        }
        record(stage, docs, chunks, null);
    }

    public static void markChunks(String stage, List<RetrievedChunk> chunks) {
        if (!active()) {
            return;
        }
        List<Long> docs = new ArrayList<>(chunks.size());
        List<Long> ids = new ArrayList<>(chunks.size());
        for (RetrievedChunk chunk : chunks) {
            docs.add(chunk.getDocumentId());
            ids.add(chunk.getChunkId());
        }
        record(stage, docs, ids, null);
    }

    public static void markNote(String stage, String detail) {
        if (!active()) {
            return;
        }
        record(stage, List.of(), List.of(), detail);
    }

    private static void record(String stage, List<Long> docs, List<Long> chunks, String detail) {
        Target target = TARGET.get();
        List<Stage> stages = STAGES.get();
        if (target == null || stages == null) {
            return;
        }
        int rank = 0;
        int blocks = 0;
        for (int i = 0; i < docs.size(); i++) {
            if (Objects.equals(docs.get(i), target.docId())) {
                blocks++;
                if (rank == 0) {
                    rank = i + 1;
                }
            }
        }
        String note = detail;
        if (target.chunkId() != null) {
            int chunkRank = chunks.indexOf(target.chunkId()) + 1;
            note = (note == null ? "" : note + "；") + "目标块名次=" + chunkRank;
        }
        stages.add(new Stage(stage, rank > 0, rank, docs.size(), blocks, note));
    }
}
