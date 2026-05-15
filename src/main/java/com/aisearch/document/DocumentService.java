package com.aisearch.document;

import com.aisearch.rag.retrieval.Bm25Retriever;
import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.DocumentSplitter;
import dev.langchain4j.data.document.splitter.DocumentSplitters;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.inmemory.InMemoryEmbeddingStore;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class DocumentService {

    private static final Logger log = LoggerFactory.getLogger(DocumentService.class);

    private final EmbeddingModel embeddingModel;
    private final InMemoryEmbeddingStore<TextSegment> embeddingStore;
    private final Bm25Retriever bm25Retriever;
    private final int maxChunkSize;
    private final int chunkOverlap;
    private final Path uploadDir;
    private final Path shaIndexPath = Path.of("data", "sha256-index.json");

    private final Map<String, String> indexedFiles = new HashMap<>();

    public record DocumentInfo(String docId, String filename, long size, long uploadTime) {}

    public DocumentService(
            EmbeddingModel embeddingModel,
            InMemoryEmbeddingStore<TextSegment> embeddingStore,
            Bm25Retriever bm25Retriever,
            @Value("${document.chunk.max-size:500}") int maxChunkSize,
            @Value("${document.chunk.overlap:50}") int chunkOverlap,
            @Value("${document.upload-dir:./data/documents}") String uploadDirStr
    ) {
        this.embeddingModel = embeddingModel;
        this.embeddingStore = embeddingStore;
        this.bm25Retriever = bm25Retriever;
        this.maxChunkSize = maxChunkSize;
        this.chunkOverlap = chunkOverlap;
        this.uploadDir = Path.of(uploadDirStr);
    }

    @PostConstruct
    public void init() {
        try {
            Files.createDirectories(this.uploadDir);
        } catch (IOException e) {
            throw new RuntimeException("无法创建上传目录: " + uploadDir, e);
        }
        loadFileIndex();
        log.info("已加载文件去重索引，共 {} 条记录", indexedFiles.size());
    }

    @SuppressWarnings("unchecked")
    private void loadFileIndex() {
        if (Files.exists(shaIndexPath)) {
            try {
                String json = Files.readString(shaIndexPath);
                if (!json.isBlank()) {
                    var map = new com.fasterxml.jackson.databind.ObjectMapper()
                            .readValue(json, Map.class);
                    indexedFiles.putAll((Map<String, String>) map);
                }
            } catch (Exception e) {
                log.warn("加载文件去重索引失败，将重建: {}", e.getMessage());
            }
        }
    }

    private void saveFileIndex() {
        try {
            String json = new com.fasterxml.jackson.databind.ObjectMapper()
                    .writerWithDefaultPrettyPrinter()
                    .writeValueAsString(indexedFiles);
            Files.writeString(shaIndexPath, json);
        } catch (Exception e) {
            log.warn("保存文件去重索引失败", e);
        }
    }

    private void saveEmbeddingStore() {
        try {
            Path storePath = Path.of("data", "embedding-store.json");
            embeddingStore.serializeToFile(storePath);
        } catch (Exception e) {
            log.error("持久化向量存储失败", e);
        }
    }

    public String uploadDocument(MultipartFile file) {
        try {
            byte[] fileBytes = file.getBytes();
            String sha256 = sha256(fileBytes);
            String existingDocId = indexedFiles.get(sha256);
            if (existingDocId != null) {
                log.info("文件重复: {} (已索引为 {})", file.getOriginalFilename(), existingDocId);
                return existingDocId;
            }

            String docId = UUID.randomUUID().toString();
            String originalFilename = file.getOriginalFilename();
            Path targetPath = uploadDir.resolve(docId + "_" + originalFilename);
            Files.copy(file.getInputStream(), targetPath, StandardCopyOption.REPLACE_EXISTING);

            String text = extractText(targetPath, originalFilename);

            Document document = Document.from(text);
            document.metadata().put("source", originalFilename);
            document.metadata().put("docId", docId);

            DocumentSplitter splitter = DocumentSplitters.recursive(maxChunkSize, chunkOverlap);
            List<TextSegment> segments = splitter.split(document);

            log.info("文档 {} 已分为 {} 个块", originalFilename, segments.size());

            List<dev.langchain4j.data.embedding.Embedding> embeddings = new ArrayList<>();
            int batchSize = 10;
            for (int i = 0; i < segments.size(); i += batchSize) {
                List<TextSegment> batch = segments.subList(i, Math.min(i + batchSize, segments.size()));
                List<dev.langchain4j.data.embedding.Embedding> batchEmbeddings =
                        embeddingModel.embedAll(batch).content();
                embeddings.addAll(batchEmbeddings);
                log.info("  Embedding 批次 {}/{} 完成 ({}条)", i / batchSize + 1,
                        (segments.size() + batchSize - 1) / batchSize, batch.size());
            }
            embeddingStore.addAll(embeddings, segments);

            for (int i = 0; i < segments.size(); i++) {
                bm25Retriever.addDocument(docId + "_" + i, segments.get(i).text(), originalFilename);
            }

            indexedFiles.put(sha256, docId);
            saveFileIndex();
            saveEmbeddingStore();

            log.info("文档上传完成: {} ({}块), 累计索引: {} 个文档块",
                    originalFilename, segments.size(), bm25Retriever.getDocumentCount());

            return docId;
        } catch (IOException e) {
            throw new RuntimeException("文档处理失败: " + file.getOriginalFilename(), e);
        }
    }

    public List<DocumentInfo> listDocuments() {
        if (!Files.exists(uploadDir)) return List.of();
        try (Stream<Path> files = Files.list(uploadDir)) {
            return files
                    .filter(p -> !Files.isDirectory(p))
                    .map(p -> {
                        String name = p.getFileName().toString();
                        int idx = name.indexOf('_');
                        String docId = idx > 0 ? name.substring(0, idx) : name;
                        String filename = idx > 0 ? name.substring(idx + 1) : name;
                        try {
                            return new DocumentInfo(docId, filename, Files.size(p), Files.getLastModifiedTime(p).toMillis());
                        } catch (IOException e) {
                            return new DocumentInfo(docId, filename, 0, 0);
                        }
                    })
                    .collect(Collectors.toList());
        } catch (IOException e) {
            log.error("读取文档列表失败", e);
            return List.of();
        }
    }

    public boolean deleteDocument(String docId) {
        try (Stream<Path> files = Files.list(uploadDir)) {
            Optional<Path> target = files
                    .filter(p -> p.getFileName().toString().startsWith(docId + "_"))
                    .findFirst();

            if (target.isEmpty()) return false;

            String filename = target.get().getFileName().toString();
            int idx = filename.indexOf('_');
            String originalName = idx > 0 ? filename.substring(idx + 1) : filename;

            Files.delete(target.get());
            bm25Retriever.deleteDocumentsBySource(originalName);
            indexedFiles.values().remove(docId);
            saveFileIndex();

            log.info("文档已删除: {} ({})", originalName, docId);
            return true;
        } catch (IOException e) {
            log.error("删除文档失败: {}", docId, e);
            return false;
        }
    }

    public void clearAll() {
        bm25Retriever.clear();

        try (Stream<Path> files = Files.list(uploadDir)) {
            files.forEach(p -> {
                try { Files.delete(p); } catch (IOException ignored) {}
            });
        } catch (IOException ignored) {}

        indexedFiles.clear();
        saveFileIndex();

        try {
            new InMemoryEmbeddingStore<TextSegment>().serializeToFile(Path.of("data", "embedding-store.json"));
        } catch (Exception e) {
            log.warn("清空向量存储文件失败", e);
        }

        log.info("所有文档和索引已清空（向量数据需重启后完全生效）");
    }

    private String extractText(Path filePath, String filename) throws IOException {
        String lower = filename.toLowerCase();
        if (lower.endsWith(".pdf")) {
            return extractPdfText(filePath);
        } else if (lower.endsWith(".docx")) {
            return extractDocxText(filePath);
        } else if (lower.endsWith(".xlsx")) {
            return extractXlsxText(filePath);
        } else {
            return Files.readString(filePath);
        }
    }

    private String extractPdfText(Path filePath) throws IOException {
        try (var reader = org.apache.pdfbox.Loader.loadPDF(filePath.toFile())) {
            var stripper = new org.apache.pdfbox.text.PDFTextStripper();
            return stripper.getText(reader);
        }
    }

    private String extractDocxText(Path filePath) throws IOException {
        try (var doc = new XWPFDocument(Files.newInputStream(filePath))) {
            return doc.getParagraphs().stream()
                    .map(p -> p.getText())
                    .filter(t -> !t.isBlank())
                    .collect(Collectors.joining("\n"));
        }
    }

    private String extractXlsxText(Path filePath) throws IOException {
        try (var workbook = new XSSFWorkbook(Files.newInputStream(filePath))) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < workbook.getNumberOfSheets(); i++) {
                var sheet = workbook.getSheetAt(i);
                sb.append("【工作表: ").append(sheet.getSheetName()).append("】\n");
                sheet.forEach(row -> {
                    StringBuilder rowSb = new StringBuilder();
                    row.forEach(cell -> {
                        String val = switch (cell.getCellType()) {
                            case STRING -> cell.getStringCellValue();
                            case NUMERIC -> String.valueOf(cell.getNumericCellValue());
                            case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
                            default -> "";
                        };
                        if (!val.isBlank()) {
                            if (rowSb.length() > 0) rowSb.append("\t");
                            rowSb.append(val);
                        }
                    });
                    if (rowSb.length() > 0) sb.append(rowSb).append("\n");
                });
            }
            return sb.toString();
        }
    }

    private String sha256(byte[] data) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(data);
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) hex.append(String.format("%02x", b));
            return hex.toString();
        } catch (Exception e) {
            throw new RuntimeException("SHA-256 计算失败", e);
        }
    }

    public int getDocumentCount() {
        return bm25Retriever.getDocumentCount();
    }

    @PreDestroy
    public void onShutdown() {
        saveEmbeddingStore();
        saveFileIndex();
        log.info("DocumentService 关闭，数据已保存");
    }
}
