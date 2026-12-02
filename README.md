# Xiaoha AI Robot —— 基于 Spring AI 的智能对话平台

一个完整的 AI 客服应用：SSE 流式对话、RAG 知识库客服、联网搜索增强、大文件分片上传与异步向量化。

## 技术栈

| 层 | 技术 |
|---|---|
| 后端 | Spring Boot 4.1 · JDK 17 · Spring AI 2.0（OpenAI 兼容端点接入 DeepSeek / 通义千问）· MyBatis-Plus |
| 存储 | PostgreSQL + PGVector（HNSW 索引、余弦距离、1536 维） |
| 前端 | Vue 3 · Vite · Pinia · Ant Design Vue · fetch-event-source |
| 搜索 | SearXNG（自建元搜索引擎） |
| 模型 | DeepSeek（对话/推理）、text-embedding-v1（向量化） |

## 核心特性

### 1. SSE 流式对话
- `text/event-stream` 全链路流式输出，前端 fetch-event-source 渲染
- DeepSeek `reasoningContent` 为累积值，后端用长度游标做差分，前端不重复渲染思考过程
- 自定义 Advisor 实现两段式落库：用户消息随请求先落库，AI 消息在 `doFinally` 按信号类型兜底落库（正常完成/用户取消/异常分别标记完整性），前端对不完整回答渲染警示

### 2. Advisor 责任链（Spring AI）
五个自定义 `StreamAdvisor`，按 `getOrder()` 编排：
- **安全护栏 Advisor（order=0）**：敏感词 / Prompt 注入词库前置拦截（词库外置 `guardrail/blocklist.txt` 可配置），命中直接短路返回拒绝文案，不调用大模型，拦截记录同样落库留痕
- **记忆 Advisor（order=2）**：按 chatId 查最近 10 条历史（倒序捞、升序注入），拼接多轮上下文
- **RAG 客服 Advisor（order=1）**：PGVector 向量检索 + 提示词模板重建
- **联网搜索 Advisor（order=1）**：SearXNG 并发抓取 10 条结果（单条 7s 超时、completeOnTimeout 兜底）
- **日志入库 Advisor（order=99）**：最内层，累积流内容并持久化

### 3. RAG 知识库客服
- Markdown 文档解析 → 切片 → 向量化 → PGVector 入库
- 向量入库以 mdStorageId 作为元数据主键，删除文档时按元数据过滤清理对应向量
- 异步解耦：上传合并后发布 Spring Event，向量化在独立线程池（核心 5 / 最大 10 / 队列 50，CallerRuns 反压，停机等待存量任务）中执行

### 4. 大文件分片上传
- 前端 spark-md5 在 **Web Worker** 中分片计算指纹（2MB/片、并发 3、单片失败重试 3 次 + 退避）
- 后端按 `fileMd5 + chunk_index` 落盘，联合唯一键保证分片幂等
- 断点续传：check 接口返回已传分片序号，前端仅补传缺失分片
- 秒传：按 fileMd5 + 状态命中（排除上传中/失败），0 字节传输直接完成
- 合并前校验分片记录数与分片文件完整性，按 chunk_index 排序合并

### 5. 统一模型接入层（工厂模式）
- `ChatModelFactory` 按 `xiaoha.chat.providers` 配置统一构建并缓存各供应商 `ChatModel`（均走 OpenAI 兼容协议，如 DashScope compatible-mode 上的 DeepSeek / Qwen）
- 切换默认供应商只改 `xiaoha.chat.provider`，新增供应商只加一段配置，不动业务代码（开闭原则）
- 收编原先散落两处的模型构造（ChatClient 自动装配注入 + 客服控制器手动 builder）；未配置 provider 时回退 Spring AI 自动装配模型，向后兼容

### 6. MCP Server（Model Context Protocol）
- 引入 `spring-ai-starter-mcp-server-webmvc`，应用即标准 MCP 服务端
- 将 **联网搜索（SearXNG）** 与 **私有知识库检索（PGVector）** 注册为 MCP 工具（`XiaohaMcpTools`，`@Tool` 注解声明）
- 任意 MCP 客户端（Claude Desktop / Cursor / 其他 Agent）经 SSE 端点（默认 `/sse`）发现并调用

### 7. Redis 分布式会话记忆（可选）
- `RedisChatMemory` 实现标准 `ChatMemory` 接口：按 chatId 隔离、Redis List 滑动窗口保留最近 N 条、TTL 自动过期，支持多实例部署
- **读穿透**：Redis 未命中（首次/过期/重启）时从 PostgreSQL 回填最近窗口，上下文不丢
- 通过 `xiaoha.chat.memory=redis` 开启；默认 `memory` 走原 DB 直查口径，行为不变、不依赖 Redis

### 8. 接口鉴权与可观测性
- **Token 鉴权拦截器**：配置 `xiaoha.auth.token`（环境变量 `XIAOHA_AUTH_TOKEN`）后，`/chat/**` 与 `/customer-service/**` 强制校验 `X-Auth-Token` 请求头，缺失或不匹配返回 401；不配置则放行（本地开发向后兼容），前端经 `VITE_AUTH_TOKEN`（见 `.env.example`）注入同一 token
- **Actuator + Micrometer**：暴露 `/actuator/health`、`/actuator/metrics`；自定义业务指标 `xiaoha.chat.request.total`（按 endpoint / networkSearch 打标），对话调用量可直接查询

## 快速开始

### 后端
```bash
# 1. 准备 PostgreSQL 并启用 pgvector 扩展，执行 src/main/resources/sql/chunk_upload.sql 建分片表
# 2. 配置模型 API Key（DashScope / DeepSeek）
export DASHSCOPE_API_KEY=sk-your-api-key

# 3. 启动
cd backend
mvn spring-boot:run
```

### 前端
```bash
cd frontend
npm install
npm run dev
```

### 可选组件
- SearXNG（联网搜索）：`docker run -p 8888:8080 searxng/searxng`
- Redis（可选，`xiaoha.chat.memory=redis` 时启用分布式会话记忆）：`docker run -p 6379:6379 redis`

## 项目结构

```
├── backend/                    # Spring Boot 后端
│   └── src/main/java/org/gan/ai/robot/
│       ├── advisor/            # 自定义 Advisor 链（护栏/记忆/RAG/联网/落库）
│       ├── config/             # 线程池、ChatClient、MCP Server、WebMvc 鉴权等配置
│       ├── factory/            # 统一模型接入层（ChatModelFactory 工厂）
│       ├── memory/             # Redis 分布式会话记忆（ChatMemory 实现）
│       ├── interceptor/        # Token 鉴权拦截器
│       ├── controller/         # SSE 对话、知识库、分片上传接口
│       ├── service/            # 业务实现
│       ├── tools/              # MCP 工具（联网搜索 / 知识库检索）与业务工具
│       └── event/              # 向量化异步事件
└── frontend/                   # Vue 3 前端
    └── src/
        ├── utils/              # 分片上传、Web Worker MD5
        └── views/              # 聊天页、知识库管理页
```

## 已知边界与取舍

如实记录当前版本的简化处理，避免误导：

- **接口鉴权默认关闭**：鉴权能力已内置（见特性 5 的 Token 拦截器），默认不配置 token 以便本地直接运行；生产部署时通过环境变量 `XIAOHA_AUTH_TOKEN` 开启
- **合并后的全量 MD5 只告警不阻断**：分片指纹在 Web Worker 中按分片计算，其拼接结果不等于合并后文件的全量 MD5（详见 `ChunkUploadServiceImpl` 注释），故合并前以"分片记录数 + 分片文件逐个存在"保证完整性，全量 MD5 仅记录日志用于核对
- **会话记忆按条数截断**：固定注入最近 10 条历史，未做 token 精确计数；Redis 分布式会话（特性 7）同样按条数滑动窗口
- **单用户自用定位**：未设计多租户与权限体系；Redis 会话记忆已按 chatId 隔离，但请求层仍无用户身份体系

## License

[MIT](LICENSE)
