package com.aisearch.rag.retrieval;

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.inmemory.InMemoryEmbeddingStore;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 语义检索器（稠密向量通道）
 * 将用户查询转为向量，在 EmbeddingStore 中做相似度搜索
 */
public class SemanticRetriever {

    private final EmbeddingModel embeddingModel;
    private final InMemoryEmbeddingStore embeddingStore;
    private final int topK;

    public SemanticRetriever(EmbeddingModel embeddingModel, InMemoryEmbeddingStore embeddingStore, int topK) {
        this.embeddingModel = embeddingModel;
        this.embeddingStore = embeddingStore;
        this.topK = topK;
    }

    /**
     * 对查询进行语义检索，返回 Top-K 结果
     */
    public List<SemanticResult> retrieve(String query) {
        Embedding queryEmbedding = embeddingModel.embed(query).content();
        List<EmbeddingMatch<TextSegment>> matches = embeddingStore.findRelevant(queryEmbedding, topK);

        return matches.stream()
                .map(match -> new SemanticResult(
                        match.embeddingId(),
                        match.score(),
                        match.embedded().text(),
                        match.embedded() != null && match.embedded().metadata() != null
                                ? match.embedded().metadata().getString("source")
                                : "unknown"
                ))
                .collect(Collectors.toList());
    }

    public int getTopK() {
        return topK;
    }

    public static class SemanticResult {
        private final String id;
        private final double score;
        private final String content;
        private final String source;

        public SemanticResult(String id, double score, String content, String source) {
            this.id = id;
            this.score = score;
            this.content = content;
            this.source = source;
        }

        public String getId() { return id; }
        public double getScore() { return score; }
        public String getContent() { return content; }
        public String getSource() { return source; }
    }
}
