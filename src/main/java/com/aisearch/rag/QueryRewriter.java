package com.aisearch.rag;

import dev.langchain4j.model.chat.ChatLanguageModel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 查询改写引擎
 * 利用 LLM 对用户原始查询进行改写和扩展，提高召回率
 * 功能：1) 拼写纠错  2) 同义扩展  3) 上下文补全
 */
@Component
public class QueryRewriter {

    private static final Logger log = LoggerFactory.getLogger(QueryRewriter.class);

    private final ChatLanguageModel chatModel;

    public QueryRewriter(ChatLanguageModel chatModel) {
        this.chatModel = chatModel;
    }

    /**
     * 根据历史对话对用户查询进行改写
     */
    public String rewrite(String userQuery, List<String> history) {
        String historyContext = buildHistoryContext(history);
        String prompt = buildRewritePrompt(userQuery, historyContext);

        try {
            String rewritten = chatModel.generate(prompt);
            String result = extractRewrittenQuery(rewritten);
            log.info("查询改写: '{}' → '{}'", userQuery, result);
            return result;
        } catch (Exception e) {
            log.warn("查询改写失败，使用原始查询: {}", userQuery, e);
            return userQuery;
        }
    }

    /**
     * 简单改写（无历史对话时使用）
     */
    public String rewrite(String userQuery) {
        return rewrite(userQuery, List.of());
    }

    private String buildHistoryContext(List<String> history) {
        if (history == null || history.isEmpty()) {
            return "无历史对话";
        }
        StringBuilder sb = new StringBuilder("历史对话:\n");
        for (int i = 0; i < history.size(); i++) {
            sb.append("  [").append(i + 1).append("] ").append(history.get(i)).append("\n");
        }
        return sb.toString();
    }

    private String buildRewritePrompt(String query, String historyContext) {
        return """
                你是一个专业的查询改写助手。你的任务是根据用户当前问题（可能指代不清、缺少上下文），
                结合历史对话，将其改写成独立、完整、清晰的搜索查询。

                要求：
                - 保持原始意图不变
                - 补充必要的上下文信息（如代词指代的具体内容）
                - 提取核心关键词，便于检索匹配
                - 直接输出改写后的查询，不要解释

                """ + historyContext + "\n当前问题: " + query + "\n\n改写后的查询:";
    }

    /**
     * 从 LLM 回复中提取改写后的查询文本
     */
    private String extractRewrittenQuery(String response) {
        String trimmed = response.trim();
        // 去除可能的引号和多余标记
        if (trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
            trimmed = trimmed.substring(1, trimmed.length() - 1);
        }
        return trimmed;
    }
}
