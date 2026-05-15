package com.aisearch.config;

import com.aisearch.rag.retrieval.Bm25Retriever;
import com.aisearch.rag.retrieval.HybridRetriever;
import com.aisearch.rag.retrieval.SemanticRetriever;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.model.openai.OpenAiEmbeddingModel;
import dev.langchain4j.store.embedding.inmemory.InMemoryEmbeddingStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

@Configuration
public class AppConfig {

    private static final Logger log = LoggerFactory.getLogger(AppConfig.class);

    private static final Path EMBEDDING_STORE_PATH = Path.of("data", "embedding-store.json");

    @Bean
    public ChatLanguageModel chatLanguageModel(
            @Value("${langchain4j.chat-model.base-url}") String baseUrl,
            @Value("${langchain4j.chat-model.api-key}") String apiKey,
            @Value("${langchain4j.chat-model.model-name}") String modelName,
            @Value("${langchain4j.chat-model.temperature}") double temperature,
            @Value("${langchain4j.chat-model.max-tokens}") int maxTokens
    ) {
        return OpenAiChatModel.builder()
                .baseUrl(baseUrl)
                .apiKey(apiKey)
                .modelName(modelName)
                .temperature(temperature)
                .maxTokens(maxTokens)
                .timeout(Duration.ofSeconds(60))
                .maxRetries(3)
                .logRequests(false)
                .logResponses(false)
                .build();
    }

    @Bean
    public EmbeddingModel embeddingModel(
            @Value("${langchain4j.embedding-model.base-url}") String baseUrl,
            @Value("${langchain4j.embedding-model.api-key}") String apiKey,
            @Value("${langchain4j.embedding-model.model-name}") String modelName
    ) {
        return OpenAiEmbeddingModel.builder()
                .baseUrl(baseUrl)
                .apiKey(apiKey)
                .modelName(modelName)
                .timeout(Duration.ofSeconds(60))
                .maxRetries(3)
                .logRequests(false)
                .logResponses(false)
                .build();
    }

    @Bean
    public InMemoryEmbeddingStore<TextSegment> embeddingStore() {
        if (Files.exists(EMBEDDING_STORE_PATH)) {
            try {
                InMemoryEmbeddingStore<TextSegment> loaded = InMemoryEmbeddingStore.fromFile(EMBEDDING_STORE_PATH);
                log.info("已加载持久化的向量存储 ({} bytes)", Files.size(EMBEDDING_STORE_PATH));
                return loaded;
            } catch (Exception e) {
                log.warn("加载向量存储失败，将创建新的: {}", e.getMessage());
            }
        }
        return new InMemoryEmbeddingStore<>();
    }

    @Bean
    public SemanticRetriever semanticRetriever(
            EmbeddingModel embeddingModel,
            InMemoryEmbeddingStore embeddingStore,
            @Value("${retrieval.semantic.top-k}") int topK
    ) {
        return new SemanticRetriever(embeddingModel, embeddingStore, topK);
    }

    @Bean
    public Bm25Retriever bm25Retriever(
            @Value("${retrieval.bm25.top-k}") int topK
    ) {
        return new Bm25Retriever(topK, Path.of("data", "bm25-index"));
    }

    @Bean
    public HybridRetriever hybridRetriever(
            SemanticRetriever semanticRetriever,
            Bm25Retriever bm25Retriever,
            @Value("${retrieval.hybrid.top-k}") int topK,
            @Value("${retrieval.hybrid.rrf-constant}") int rrfConstant
    ) {
        return new HybridRetriever(semanticRetriever, bm25Retriever, topK, rrfConstant);
    }
}
