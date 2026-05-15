package com.aisearch.model;

import java.util.List;

public class ChatResponse {

    private String answer;
    private List<Reference> references;
    private String sessionId;
    private RetrievalDetail retrievalDetail;

    public ChatResponse(String answer, List<Reference> references, String sessionId, RetrievalDetail retrievalDetail) {
        this.answer = answer;
        this.references = references;
        this.sessionId = sessionId;
        this.retrievalDetail = retrievalDetail;
    }

    public String getAnswer() {
        return answer;
    }

    public List<Reference> getReferences() {
        return references;
    }

    public String getSessionId() {
        return sessionId;
    }

    public RetrievalDetail getRetrievalDetail() {
        return retrievalDetail;
    }

    public static class Reference {
        private String title;
        private String content;
        private double score;
        private String source;

        public Reference(String title, String content, double score, String source) {
            this.title = title;
            this.content = content;
            this.score = score;
            this.source = source;
        }

        public String getTitle() {
            return title;
        }

        public String getContent() {
            return content;
        }

        public double getScore() {
            return score;
        }

        public String getSource() {
            return source;
        }
    }

    public static class RetrievalDetail {
        private List<RetrievalItem> semanticResults;
        private List<RetrievalItem> bm25Results;
        private List<RetrievalItem> hybridResults;
        private String queryAfterRewrite;

        public RetrievalDetail(List<RetrievalItem> semanticResults, List<RetrievalItem> bm25Results,
                               List<RetrievalItem> hybridResults, String queryAfterRewrite) {
            this.semanticResults = semanticResults;
            this.bm25Results = bm25Results;
            this.hybridResults = hybridResults;
            this.queryAfterRewrite = queryAfterRewrite;
        }

        public List<RetrievalItem> getSemanticResults() {
            return semanticResults;
        }

        public List<RetrievalItem> getBm25Results() {
            return bm25Results;
        }

        public List<RetrievalItem> getHybridResults() {
            return hybridResults;
        }

        public String getQueryAfterRewrite() {
            return queryAfterRewrite;
        }
    }

    public static class RetrievalItem {
        private String content;
        private double score;
        private String source;

        public RetrievalItem(String content, double score, String source) {
            this.content = content;
            this.score = score;
            this.source = source;
        }

        public String getContent() {
            return content;
        }

        public double getScore() {
            return score;
        }

        public String getSource() {
            return source;
        }
    }
}
