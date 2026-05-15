package com.aisearch.rag;

import com.aisearch.memory.ChatMemoryService;
import com.aisearch.memory.LongTermMemoryService;
import com.aisearch.model.ChatResponse;
import com.aisearch.rag.retrieval.HybridRetriever;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class RagService {

    private static final Logger log = LoggerFactory.getLogger(RagService.class);

    private final QueryRewriter queryRewriter;
    private final HybridRetriever hybridRetriever;
    private final AnswerGenerator answerGenerator;
    private final ChatMemoryService chatMemoryService;
    private final LongTermMemoryService longTermMemoryService;

    public RagService(QueryRewriter queryRewriter, HybridRetriever hybridRetriever,
                      AnswerGenerator answerGenerator, ChatMemoryService chatMemoryService,
                      LongTermMemoryService longTermMemoryService) {
        this.queryRewriter = queryRewriter;
        this.hybridRetriever = hybridRetriever;
        this.answerGenerator = answerGenerator;
        this.chatMemoryService = chatMemoryService;
        this.longTermMemoryService = longTermMemoryService;
    }

    public ChatResponse processQuery(String userQuery, String sessionId, boolean useHybrid) {
        List<String> history = chatMemoryService.getHistory(sessionId);
        String rewrittenQuery = queryRewriter.rewrite(userQuery, history);

        HybridRetriever.HybridResult hybridResult = hybridRetriever.hybridRetrieve(rewrittenQuery);
        List<HybridRetriever.FusedResult> fusedResults = hybridResult.getFusedResults();

        log.info("混合检索完成，融合结果数: {}", fusedResults.size());

        String userContext = longTermMemoryService.buildContextPrompt(sessionId);
        String answer = answerGenerator.generate(rewrittenQuery, fusedResults, userContext);
        chatMemoryService.addExchange(sessionId, userQuery, answer);

        return buildResponse(userQuery, answer, fusedResults, hybridResult, rewrittenQuery, sessionId);
    }

    private ChatResponse buildResponse(
            String userQuery, String answer,
            List<HybridRetriever.FusedResult> fusedResults,
            HybridRetriever.HybridResult hybridResult,
            String rewrittenQuery, String sessionId
    ) {
        List<ChatResponse.Reference> references = fusedResults.stream()
                .map(fr -> new ChatResponse.Reference(
                        fr.getSource(),
                        fr.getContent(),
                        fr.getRrfScore(),
                        fr.getSource()
                ))
                .collect(Collectors.toList());

        List<ChatResponse.RetrievalItem> semanticItems = hybridResult.getSemanticResults().stream()
                .map(r -> new ChatResponse.RetrievalItem(r.getContent(), r.getScore(), r.getSource()))
                .collect(Collectors.toList());

        List<ChatResponse.RetrievalItem> bm25Items = hybridResult.getBm25Results().stream()
                .map(r -> new ChatResponse.RetrievalItem(r.getContent(), r.getScore(), r.getSource()))
                .collect(Collectors.toList());

        List<ChatResponse.RetrievalItem> hybridItems = fusedResults.stream()
                .map(r -> new ChatResponse.RetrievalItem(r.getContent(), r.getRrfScore(), r.getSource()))
                .collect(Collectors.toList());

        var detail = new ChatResponse.RetrievalDetail(semanticItems, bm25Items, hybridItems, rewrittenQuery);

        return new ChatResponse(answer, references, sessionId, detail);
    }
}
