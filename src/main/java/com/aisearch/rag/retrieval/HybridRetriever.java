package com.aisearch.rag.retrieval;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 双通道混合检索器
 * 融合策略：Reciprocal Rank Fusion (RRF)
 * RRF_score = Σ 1/(k + rank_i)
 * 其中 rank_i 是文档在通道 i 中的排名，k 是 RRF 常数
 */
public class HybridRetriever {

    private static final Logger log = LoggerFactory.getLogger(HybridRetriever.class);

    private final SemanticRetriever semanticRetriever;
    private final Bm25Retriever bm25Retriever;
    private final int topK;
    private final int rrfConstant;

    public HybridRetriever(SemanticRetriever semanticRetriever, Bm25Retriever bm25Retriever,
                           int topK, int rrfConstant) {
        this.semanticRetriever = semanticRetriever;
        this.bm25Retriever = bm25Retriever;
        this.topK = topK;
        this.rrfConstant = rrfConstant;
    }

    /**
     * 执行双通道混合检索
     *
     * @param query 用户查询
     * @return 包含两个通道的结果及融合结果的完整检索信息
     */
    public HybridResult hybridRetrieve(String query) {
        // 1. 语义检索
        List<SemanticRetriever.SemanticResult> semanticResults = semanticRetriever.retrieve(query);
        log.info("语义检索到 {} 条结果", semanticResults.size());

        // 2. BM25 关键词检索
        List<Bm25Retriever.Bm25Result> bm25Results = bm25Retriever.retrieve(query);
        log.info("BM25 检索到 {} 条结果", bm25Results.size());

        // 3. RRF 融合
        List<FusedResult> fusedResults = fuse(semanticResults, bm25Results);

        return new HybridResult(semanticResults, bm25Results, fusedResults);
    }

    /**
     * RRF 融合算法
     * 将两个通道的结果按文档内容去重，用 RRF 分数重新排序
     */
    private List<FusedResult> fuse(
            List<SemanticRetriever.SemanticResult> semanticResults,
            List<Bm25Retriever.Bm25Result> bm25Results
    ) {
        // 以内容为 key 聚合各通道排名
        Map<String, FusedResult> fusedMap = new LinkedHashMap<>();

        // 语义通道：rank 从 1 开始
        for (int i = 0; i < semanticResults.size(); i++) {
            var r = semanticResults.get(i);
            fusedMap.computeIfAbsent(r.getContent(), k ->
                    new FusedResult(r.getContent(), r.getSource())
            ).addSemanticRank(i + 1, r.getScore());
        }

        // BM25 通道：rank 从 1 开始
        for (int i = 0; i < bm25Results.size(); i++) {
            var r = bm25Results.get(i);
            fusedMap.computeIfAbsent(r.getContent(), k ->
                    new FusedResult(r.getContent(), r.getSource())
            ).addBm25Rank(i + 1, r.getScore());
        }

        // 计算 RRF 分数并排序
        return fusedMap.values().stream()
                .peek(fr -> fr.calculateRRF(rrfConstant))
                .sorted((a, b) -> Double.compare(b.getRrfScore(), a.getRrfScore()))
                .limit(topK)
                .collect(Collectors.toList());
    }

    public int getTopK() {
        return topK;
    }

    /**
     * 融合后的单条结果
     */
    public static class FusedResult {
        private final String content;
        private final String source;
        private Integer semanticRank;
        private Double semanticScore;
        private Integer bm25Rank;
        private Double bm25Score;
        private double rrfScore;

        public FusedResult(String content, String source) {
            this.content = content;
            this.source = source;
        }

        void addSemanticRank(int rank, double score) {
            this.semanticRank = rank;
            this.semanticScore = score;
        }

        void addBm25Rank(int rank, double score) {
            this.bm25Rank = rank;
            this.bm25Score = score;
        }

        void calculateRRF(int k) {
            double score = 0;
            if (semanticRank != null) {
                score += 1.0 / (k + semanticRank);
            }
            if (bm25Rank != null) {
                score += 1.0 / (k + bm25Rank);
            }
            this.rrfScore = score;
        }

        public String getContent() { return content; }
        public String getSource() { return source; }
        public double getRrfScore() { return rrfScore; }
        public Integer getSemanticRank() { return semanticRank; }
        public Double getSemanticScore() { return semanticScore; }
        public Integer getBm25Rank() { return bm25Rank; }
        public Double getBm25Score() { return bm25Score; }
    }

    /**
     * 完整的混合检索结果（包含各通道明细）
     */
    public static class HybridResult {
        private final List<SemanticRetriever.SemanticResult> semanticResults;
        private final List<Bm25Retriever.Bm25Result> bm25Results;
        private final List<FusedResult> fusedResults;

        public HybridResult(
                List<SemanticRetriever.SemanticResult> semanticResults,
                List<Bm25Retriever.Bm25Result> bm25Results,
                List<FusedResult> fusedResults
        ) {
            this.semanticResults = semanticResults;
            this.bm25Results = bm25Results;
            this.fusedResults = fusedResults;
        }

        public List<SemanticRetriever.SemanticResult> getSemanticResults() {
            return semanticResults;
        }

        public List<Bm25Retriever.Bm25Result> getBm25Results() {
            return bm25Results;
        }

        public List<FusedResult> getFusedResults() {
            return fusedResults;
        }
    }
}
