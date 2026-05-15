# AiSearch — RAG 智能问答知识库

## 项目概述
基于 Spring Boot 3 + LangChain4j + Lucene 的 RAG 检索增强生成系统。支持 PDF/Word/Excel/TXT 文档上传，混合检索（语义向量 + BM25 关键词），LLM 答案生成。

## 架构
- **后端**: Spring Boot 3.2.5, Java 21, Maven
- **语义检索**: LangChain4j InMemoryEmbeddingStore + 阿里百炼 text-embedding-v3
- **关键词检索**: Apache Lucene BM25 (FSDirectory 持久化)
- **融合**: Reciprocal Rank Fusion (RRF)
- **LLM**: DeepSeek-chat (API), 阿里百炼 Embedding (API)
- **短期记忆**: 内存 HashMap, Token 阈值 32K 触发 LLM 摘要压缩 (DeepSeek-chat)
- **长期记忆**: H2 数据库 + JPA, 用户主动录入个人偏好/信息
- **前端**: 单页 HTML (Tailwind CSS), 无框架

## 当前进度
- ✅ 项目骨架搭建
- ✅ 文档上传解析 (PDF/Word/Excel/TXT/MD)
- ✅ 混合检索 (语义 + BM25 + RRF 融合)
- ✅ LLM 答案生成 (DeepSeek-chat)
- ✅ 查询改写 (Query Rewriter)
- ✅ 对话记忆 (短期: Token阈值+LLM摘要压缩, 长期: H2持久化+主动录入)
- ✅ 文件去重 (SHA-256, 持久化到 data/sha256-index.json)
- ✅ BM25 持久化 (FSDirectory → data/bm25-index/)
- ✅ 向量持久化 (serializeToFile → data/embedding-store.json)
- ✅ 文件管理 (列表/单个删除/清空)
- ✅ Web 前端 (聊天/文档管理)
- ✅ 多格式支持 (PDF/Word/Excel/Markdown/TXT)

## 关键配置 (application.yml)
- chunk: max-size=1000, overlap=150
- retrieval: semantic/bm25/hybrid top-k=8, rrf-constant=60
- upload-dir: ./data/documents
- LLM: api.deepseek.com (deepseek-chat)
- Embedding: dashscope.aliyuncs.com (text-embedding-v3)

## API 端点
- `POST /api/chat` — 问答 (RAG 完整链路)
- `POST /api/documents/upload` — 上传文档
- `GET /api/documents` — 文档列表
- `DELETE /api/documents/{docId}` — 删除单个文档
- `DELETE /api/documents` — 清空全部
- `DELETE /api/memory/{sessionId}` — 清除短期记忆
- `GET /api/memory/{sessionId}/long-term` — 获取长期记忆
- `POST /api/memory/{sessionId}/long-term` — 保存长期记忆条目
- `DELETE /api/memory/{sessionId}/long-term/{key}` — 删除长期记忆条目
- `GET /api/health` — 健康检查

## 已修 bug & 注意事项
- loadEmbeddingStore() 曾导致 SemanticRetriever 使用空 store → 修复为在 AppConfig 中加载
- Streaming 流式输出导致数学符号乱码 → 已移除流式，使用同步 /api/chat
- 文件去重索引 (sha256-index.json) 必须持久化，否则重启后重复上传
- H2 数据库文件锁：重启前需 kill 旧进程 (taskkill /F /PID xxx)
- InMemoryEmbeddingStore 无 clear() 方法，清空后需重启完全生效
- BM25 StandardAnalyzer 对纯中文单字分词，长中文查询可能需要改写

## 记忆系统行为
- 短期记忆每轮对话保存在内存 HashMap 中，重启即丢失
- Token 估算按 2 字符 ≈ 1 token 粗略计算，超 32K 时触发摘要压缩
- 摘要压缩保留最近 4 轮完整对话，早期对话由 DeepSeek 压缩为 100-200 字摘要
- 长期记忆通过 H2 + JPA 持久化，重启后保留
- 长期记忆内容自动注入 AnswerGenerator Prompt，让 LLM 了解用户偏好

## 当前待做 / 可改进
- 向量数据库替换（Milvus/Pgvector）以支持生产规模
- 前端流式输出（如需，需用 OpenAiStreamingChatModel + SseEmitter）
- Docker 部署
- 更多文档管理（重命名、预览）
