# RAG-Insight

基于 **Spring Boot 3 + LangChain4j + Lucene** 的 RAG 智能问答知识库系统。支持多格式文档上传，混合检索（语义向量 + BM25 关键词），LLM 答案生成。

## 架构概览

```
用户输入 → QueryRewriter(LLM改写) → HybridRetriever(BM25 + 语义向量)
         → AnswerGenerator(LLM生成) → 返回结果
```

| 组件 | 技术选型 |
|---|---|
| 后端框架 | Spring Boot 3.2.5, Java 21, Maven |
| 语义检索 | LangChain4j InMemoryEmbeddingStore + 阿里百炼 text-embedding-v3 |
| 关键词检索 | Apache Lucene BM25 (FSDirectory 持久化) |
| 检索融合 | Reciprocal Rank Fusion (RRF) |
| LLM 推理 | DeepSeek-chat (API) |
| 短期记忆 | 暂存于内存，超 32K Token 触发 LLM 摘要压缩 |
| 长期记忆 | H2 + JPA，用户主动录入个人偏好/信息 |
| 前端 | 单页 HTML (Tailwind CSS)，零框架依赖 |

## 快速开始

### 前置条件

- JDK 21+
- Maven 3.8+

### 配置

1. 在 `src/main/resources/application.yml` 中配置 API Key（或通过环境变量注入）：

```yaml
langchain4j:
  chat-model:
    base-url: https://api.deepseek.com
    api-key: ${DEEPSEEK_API_KEY}
    model-name: deepseek-chat
    temperature: 0.7
    max-tokens: 2048
  embedding-model:
    base-url: https://dashscope.aliyuncs.com/compatible-mode/v1
    api-key: ${DASHSCOPE_API_KEY}
    model-name: text-embedding-v3
```

2. 设置环境变量：

```bash
export DEEPSEEK_API_KEY=sk-your-key-here
export DASHSCOPE_API_KEY=sk-your-key-here
```

### 运行

```bash
mvn spring-boot:run
```

访问 http://localhost:8080 即可使用。

## API 接口

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/chat` | 问答（RAG 完整链路） |
| POST | `/api/documents/upload` | 上传文档 |
| GET | `/api/documents` | 文档列表 |
| DELETE | `/api/documents/{docId}` | 删除单个文档 |
| DELETE | `/api/documents` | 清空全部 |
| DELETE | `/api/memory/{sessionId}` | 清除短期记忆 |
| GET | `/api/memory/{sessionId}/long-term` | 获取长期记忆 |
| POST | `/api/memory/{sessionId}/long-term` | 保存长期记忆 |
| DELETE | `/api/memory/{sessionId}/long-term/{key}` | 删除长期记忆条目 |
| GET | `/api/health` | 健康检查 |

## 支持的文档格式

- PDF (`.pdf`)
- Word (`.docx`)
- Excel (`.xlsx`)
- Markdown (`.md`)
- 纯文本 (`.txt`)

## 文档处理参数

| 参数 | 默认值 | 说明 |
|---|---|---|
| chunk.max-size | 1000 | 文档分块大小（字符） |
| chunk.overlap | 150 | 分块重叠大小（字符） |
| retrieval.top-k | 8 | 检索返回结果数 |
| rrf-constant | 60 | RRF 融合常数 |

## License

MIT
