package com.aisearch.memory;

import dev.langchain4j.model.chat.ChatLanguageModel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * 对话记忆管理服务
 * 短期记忆：保存当前会话的对话历史，超 Token 阈值时触发 LLM 摘要压缩
 * 长期记忆：通过 LongTermMemoryService 持久化到 H2
 */
@Service
public class ChatMemoryService {

    private static final Logger log = LoggerFactory.getLogger(ChatMemoryService.class);

    private final ChatLanguageModel chatModel;

    // 会话内存存储，key=sessionId, value=对话历史列表
    private final Map<String, List<String>> sessionMemory = new HashMap<>();

    // Token 预估阈值（粗略估计：中英文混合约 2 字符 ≈ 1 token）
    private static final int TOKEN_THRESHOLD = 32_000;
    private static final int CHARS_PER_TOKEN = 2;

    public ChatMemoryService(ChatLanguageModel chatModel) {
        this.chatModel = chatModel;
    }

    /**
     * 获取指定会话的历史记录
     */
    public List<String> getHistory(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return List.of();
        }
        return sessionMemory.getOrDefault(sessionId, List.of());
    }


    /**
     * 保存一次问答交换到记忆，超出阈值时触发摘要压缩
     */
    public void addExchange(String sessionId, String query, String answer) {
        if (sessionId == null || sessionId.isBlank()) {
            return;
        }

        List<String> history = sessionMemory.computeIfAbsent(sessionId, k -> new ArrayList<>());
        history.add("用户: " + query);
        history.add("助手: " + answer);

        // 检查 Token 总量是否超阈值，触发摘要压缩
        if (estimateTokens(history) > TOKEN_THRESHOLD) {
            compressHistory(history);
        }

        log.info("会话 {} 已保存对话，当前 {} 条消息", sessionId, history.size());
    }

    /**
     * 清空会话记忆
     */
    public void clearSession(String sessionId) {
        if (sessionId != null) {
            sessionMemory.remove(sessionId);
            log.info("会话 {} 记忆已清除", sessionId);
        }
    }

    /**
     * 生成本次会话的 sessionId
     */
    public String createSession() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    // ========== Token 估算与摘要压缩 ==========

    /**
     * 粗略估算文本 Token 数：字符数 ÷ 每 Token 字符数
     */
    private int estimateTokens(List<String> messages) {
        int totalChars = 0;
        for (String msg : messages) {
            totalChars += msg.length();
        }
        return totalChars / CHARS_PER_TOKEN;
    }

    /**
     * 对早期对话进行 LLM 摘要压缩，保留最近若干轮完整对话
     */
    private void compressHistory(List<String> history) {
        // 保留最近 4 轮（8 条消息）不动
        int keepRecent = 8;
        if (history.size() <= keepRecent + 2) return;

        int splitIndex = history.size() - keepRecent;
        List<String> toSummarize = history.subList(0, splitIndex);
        List<String> recent = history.subList(splitIndex, history.size());

        String summary = summarizeWithLlm(toSummarize);
        if (summary == null) return;

        history.clear();
        history.add("【历史摘要】" + summary);
        history.addAll(recent);

        log.info("对话摘要压缩完成，压缩后共 {} 条消息", history.size());
    }

    /**
     * 调用 LLM 生成对话摘要
     */
    private String summarizeWithLlm(List<String> messages) {
        String dialogText = String.join("\n", messages);

        String prompt = """
                请你对以下AI助手和用户的对话历史进行摘要，要求：
                1. 简洁明了，控制在100-200字，只保留核心信息：用户的需求、已执行的操作、关键结果；
                2. 不要遗漏重要参数（如用户提供的手机号、预约信息、查询的商家名称）；
                3. 语言口语化，符合对话上下文逻辑；
                4. 不要添加额外内容，只基于提供的对话生成摘要。

                对话历史：
                %s
                """.formatted(dialogText);

        try {
            String result = chatModel.generate(prompt);
            return result.trim();
        } catch (Exception e) {
            log.warn("对话摘要生成失败，将直接丢弃早期对话: {}", e.getMessage());
            return null;
        }
    }
}
