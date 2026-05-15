package com.aisearch.rag.retrieval;

import jakarta.annotation.PreDestroy;
import org.apache.lucene.analysis.Analyzer;
import org.apache.lucene.analysis.standard.StandardAnalyzer;
import org.apache.lucene.document.*;
import org.apache.lucene.index.*;
import org.apache.lucene.queryparser.classic.QueryParser;
import org.apache.lucene.search.*;
import org.apache.lucene.store.Directory;
import org.apache.lucene.store.FSDirectory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * BM25 关键词检索器（稀疏通道）
 * 基于 Apache Lucene，使用 FSDirectory 持久化到磁盘
 * 单 IndexWriter 模式，支持中英文混合检索
 */
public class Bm25Retriever {

    private static final Logger log = LoggerFactory.getLogger(Bm25Retriever.class);

    private final Directory directory;
    private final Analyzer analyzer;
    private final IndexWriter writer;
    private final int topK;

    private static final String FIELD_CONTENT = "content";
    private static final String FIELD_SOURCE = "source";

    public Bm25Retriever(int topK, Path indexPath) {
        this.topK = topK;
        this.analyzer = new StandardAnalyzer();

        try {
            java.nio.file.Files.createDirectories(indexPath);
            this.directory = FSDirectory.open(indexPath);
            IndexWriterConfig config = new IndexWriterConfig(analyzer);
            config.setOpenMode(IndexWriterConfig.OpenMode.CREATE_OR_APPEND);
            this.writer = new IndexWriter(directory, config);

            log.info("BM25 索引已打开，位置: {}", indexPath);
        } catch (IOException e) {
            throw new RuntimeException("无法打开 BM25 索引目录: " + indexPath, e);
        }
    }

    /**
     * 添加文档到索引
     */
    public synchronized void addDocument(String id, String content, String source) {
        try {
            Document doc = new Document();
            doc.add(new StringField("id", id, Field.Store.YES));
            doc.add(new TextField(FIELD_CONTENT, content, Field.Store.YES));
            doc.add(new StringField(FIELD_SOURCE, source, Field.Store.YES));
            writer.addDocument(doc);
            writer.commit();
        } catch (Exception e) {
            log.error("BM25 索引添加文档失败: {}", id, e);
        }
    }

    /**
     * 批量添加文档
     */
    public synchronized void addDocuments(List<String> ids, List<String> contents, String source) {
        try {
            for (int i = 0; i < ids.size(); i++) {
                Document doc = new Document();
                doc.add(new StringField("id", ids.get(i), Field.Store.YES));
                doc.add(new TextField(FIELD_CONTENT, contents.get(i), Field.Store.YES));
                doc.add(new StringField(FIELD_SOURCE, source, Field.Store.YES));
                writer.addDocument(doc);
            }
            writer.commit();
            log.info("BM25 批量索引 {} 条完成", ids.size());
        } catch (Exception e) {
            log.error("BM25 批量索引失败", e);
        }
    }

    /**
     * 检索
     */
    public synchronized List<Bm25Result> retrieve(String query) {
        List<Bm25Result> results = new ArrayList<>();
        try {
            writer.commit();  // 确保可见性
            try (IndexReader reader = DirectoryReader.open(directory)) {
                IndexSearcher searcher = new IndexSearcher(reader);

                QueryParser parser = new QueryParser(FIELD_CONTENT, analyzer);
                parser.setDefaultOperator(QueryParser.Operator.OR);

                Query luceneQuery = parser.parse(QueryParser.escape(query));
                TopDocs topDocs = searcher.search(luceneQuery, topK);

                for (ScoreDoc scoreDoc : topDocs.scoreDocs) {
                    org.apache.lucene.document.Document doc = searcher.doc(scoreDoc.doc);
                    results.add(new Bm25Result(
                            doc.get("id"),
                            scoreDoc.score,
                            doc.get(FIELD_CONTENT),
                            doc.get(FIELD_SOURCE)
                    ));
                }
            }
        } catch (Exception e) {
            log.error("BM25 检索失败", e);
        }
        return results;
    }

    /**
     * 按来源文件名删除文档
     */
    public synchronized void deleteDocumentsBySource(String source) {
        try {
            writer.deleteDocuments(new Term(FIELD_SOURCE, source));
            writer.commit();
            log.info("BM25 已删除来源为 '{}' 的文档", source);
        } catch (IOException e) {
            log.error("BM25 按来源删除失败: {}", source, e);
        }
    }

    /**
     * 清空索引
     */
    public synchronized void clear() {
        try {
            writer.deleteAll();
            writer.commit();
            log.info("BM25 索引已清空");
        } catch (IOException e) {
            log.error("清空 BM25 索引失败", e);
        }
    }

    public int getDocumentCount() {
        try {
            writer.commit();
            try (IndexReader reader = DirectoryReader.open(directory)) {
                return reader.numDocs();
            }
        } catch (Exception e) {
            log.error("读取 BM25 文档数失败", e);
            return -1;
        }
    }

    @PreDestroy
    public void close() {
        try {
            writer.close();
            directory.close();
            log.info("BM25 索引已关闭");
        } catch (IOException e) {
            log.error("关闭 BM25 索引失败", e);
        }
    }

    public static class Bm25Result {
        private final String id;
        private final double score;
        private final String content;
        private final String source;

        public Bm25Result(String id, double score, String content, String source) {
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
