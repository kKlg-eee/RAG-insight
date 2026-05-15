package com.aisearch.controller;

import com.aisearch.document.DocumentService;
import com.aisearch.memory.ChatMemoryService;
import com.aisearch.memory.LongTermMemoryService;
import com.aisearch.model.ChatRequest;
import com.aisearch.model.ChatResponse;
import com.aisearch.rag.RagService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class ChatController {

    private static final Logger log = LoggerFactory.getLogger(ChatController.class);

    private final RagService ragService;
    private final DocumentService documentService;
    private final ChatMemoryService chatMemoryService;
    private final LongTermMemoryService longTermMemoryService;

    public ChatController(RagService ragService, DocumentService documentService,
                          ChatMemoryService chatMemoryService,
                          LongTermMemoryService longTermMemoryService) {
        this.ragService = ragService;
        this.documentService = documentService;
        this.chatMemoryService = chatMemoryService;
        this.longTermMemoryService = longTermMemoryService;
    }

    @PostMapping("/chat")
    public ResponseEntity<ChatResponse> chat(@Valid @RequestBody ChatRequest request) {
        String sessionId = request.getSessionId();
        if (sessionId == null || sessionId.isBlank()) {
            sessionId = chatMemoryService.createSession();
        }

        ChatResponse response = ragService.processQuery(
                request.getMessage(),
                sessionId,
                request.isUseHybrid()
        );

        return ResponseEntity.ok(response);
    }

    @PostMapping("/documents/upload")
    public ResponseEntity<Map<String, Object>> uploadDocument(@RequestParam("file") MultipartFile file) {
        if (file.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "文件为空"));
        }

        String docId = documentService.uploadDocument(file);
        int totalDocs = documentService.getDocumentCount();

        log.info("文档上传成功: {}, docId={}, 总文档块数={}", file.getOriginalFilename(), docId, totalDocs);

        return ResponseEntity.ok(Map.of(
                "docId", docId,
                "filename", file.getOriginalFilename(),
                "totalChunks", totalDocs,
                "status", "success"
        ));
    }

    @GetMapping("/documents")
    public ResponseEntity<?> listDocuments() {
        return ResponseEntity.ok(documentService.listDocuments());
    }

    @DeleteMapping("/documents/{docId}")
    public ResponseEntity<Map<String, Object>> deleteDocument(@PathVariable String docId) {
        boolean deleted = documentService.deleteDocument(docId);
        if (deleted) {
            return ResponseEntity.ok(Map.of("status", "deleted", "docId", docId));
        }
        return ResponseEntity.notFound().build();
    }

    @DeleteMapping("/documents")
    public ResponseEntity<Map<String, String>> clearAllDocuments() {
        documentService.clearAll();
        return ResponseEntity.ok(Map.of("status", "cleared"));
    }

    @DeleteMapping("/memory/{sessionId}")
    public ResponseEntity<Map<String, String>> clearMemory(@PathVariable String sessionId) {
        chatMemoryService.clearSession(sessionId);
        return ResponseEntity.ok(Map.of("status", "cleared", "sessionId", sessionId));
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        return ResponseEntity.ok(Map.of(
                "status", "UP",
                "documents", documentService.getDocumentCount()
        ));
    }

    // ========== 长期记忆 API ==========

    @GetMapping("/memory/{sessionId}/long-term")
    public ResponseEntity<Map<String, String>> getLongTermMemory(@PathVariable String sessionId) {
        return ResponseEntity.ok(longTermMemoryService.getAll(sessionId));
    }

    @PostMapping("/memory/{sessionId}/long-term")
    public ResponseEntity<Map<String, Object>> saveLongTermMemory(
            @PathVariable String sessionId,
            @RequestBody Map<String, String> body) {
        String key = body.get("key");
        String value = body.get("value");
        if (key == null || key.isBlank() || value == null || value.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "key 和 value 不能为空"));
        }
        longTermMemoryService.save(sessionId, key.trim(), value.trim());
        return ResponseEntity.ok(Map.of("status", "saved", "key", key));
    }

    @DeleteMapping("/memory/{sessionId}/long-term/{key}")
    public ResponseEntity<Map<String, String>> deleteLongTermMemory(
            @PathVariable String sessionId, @PathVariable String key) {
        longTermMemoryService.delete(sessionId, key);
        return ResponseEntity.ok(Map.of("status", "deleted", "key", key));
    }

    @GetMapping("/debug")
    public ResponseEntity<Map<String, Object>> debug() {
        int docCount = documentService.getDocumentCount();
        return ResponseEntity.ok(Map.of(
                "bm25DocCount", docCount,
                "status", docCount > 0 ? "有数据" : "索引中无数据"
        ));
    }
}
