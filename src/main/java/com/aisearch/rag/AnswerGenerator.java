package com.aisearch.rag;

import com.aisearch.rag.retrieval.HybridRetriever;
import dev.langchain4j.model.chat.ChatLanguageModel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class AnswerGenerator {

    private static final Logger log = LoggerFactory.getLogger(AnswerGenerator.class);

    private final ChatLanguageModel chatModel;

    public AnswerGenerator(ChatLanguageModel chatModel) {
        this.chatModel = chatModel;
    }

    public String generate(String userQuery, List<HybridRetriever.FusedResult> contexts, String userContext) {
        String contextText = formatContexts(contexts);
        String prompt = buildPrompt(userQuery, contextText, userContext);

        log.info("生成回答...");
        long start = System.currentTimeMillis();
        String answer = chatModel.generate(prompt);
        long elapsed = System.currentTimeMillis() - start;
        log.info("回答生成完成，耗时 {}ms", elapsed);

        return answer;
    }

    private String formatContexts(List<HybridRetriever.FusedResult> contexts) {
        if (contexts == null || contexts.isEmpty()) {
            return "未找到相关文档内容。";
        }

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < contexts.size(); i++) {
            var ctx = contexts.get(i);
            sb.append("【文档 ").append(i + 1).append("】");
            if (ctx.getSource() != null) {
                sb.append(" 来源: ").append(ctx.getSource());
            }
            sb.append(" 相关度: ").append(String.format("%.4f", ctx.getRrfScore()));
            sb.append("\n").append(ctx.getContent()).append("\n\n");
        }
        return sb.toString();
    }

    private String buildPrompt(String query, String context, String userContext) {
        String userInfoSection = userContext.isBlank() ? "" :
                "\n===== 用户信息 =====\n" + userContext +
                "请根据以上用户信息调整回答风格和内容。\n";

        return """
                你是一个智能问答助手。请基于以下提供的文档内容回答用户的问题。

                要求：
                - 严格基于提供的文档内容回答，不要编造信息
                - 如果文档中没有足够的信息回答，请如实告知
                - 回答要详细、完整，包含具体的数值、结论和细节
                - 用口语化的自然语言直接回答，不要使用[文档N]这类标记
                - 可以自然提及信息来源，例如"根据文档中提到..."

                """ + userInfoSection + "\n===== 参考文档 =====\n" + context + "\n===== 用户问题 =====\n" + query + "\n===== 回答 =====\n";
    }
}
