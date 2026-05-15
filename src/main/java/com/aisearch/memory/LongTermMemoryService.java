package com.aisearch.memory;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class LongTermMemoryService {

    private static final Logger log = LoggerFactory.getLogger(LongTermMemoryService.class);

    private final LongTermMemoryRepository repository;

    public LongTermMemoryService(LongTermMemoryRepository repository) {
        this.repository = repository;
    }

    public LongTermMemory save(String sessionId, String key, String value) {
        var existing = repository.findBySessionIdAndKey(sessionId, key);
        if (existing.isPresent()) {
            var entry = existing.get();
            entry.setValue(value);
            entry.setUpdatedAt(LocalDateTime.now());
            log.info("长期记忆已更新: session={}, key={}", sessionId, key);
            return repository.save(entry);
        }
        var entry = new LongTermMemory(sessionId, key, value);
        log.info("长期记忆已保存: session={}, key={}", sessionId, key);
        return repository.save(entry);
    }

    public Map<String, String> getAll(String sessionId) {
        return repository.findBySessionId(sessionId).stream()
                .collect(Collectors.toMap(LongTermMemory::getKey, LongTermMemory::getValue));
    }

    public void delete(String sessionId, String key) {
        repository.deleteBySessionIdAndKey(sessionId, key);
        log.info("长期记忆已删除: session={}, key={}", sessionId, key);
    }

    public String buildContextPrompt(String sessionId) {
        Map<String, String> memories = getAll(sessionId);
        if (memories.isEmpty()) return "";
        return memories.entrySet().stream()
                .map(e -> "- " + e.getKey() + "：" + e.getValue())
                .collect(Collectors.joining("\n", "【用户个人偏好信息】\n", "\n"));
    }
}
