# AI-Ops —— 基于 RAG 的智能运维问答系统

> 一个轻量级的智能运维（AIOps）助手：将运维故障编码知识库向量化存入 Redis，结合大模型 + RAG（检索增强生成）实现流式问答，并提供会话记忆能力。

[![Java](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)]()
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5.5-6DB33F?logo=springboot&logoColor=white)]()
[![Spring AI](https://img.shields.io/badge/Spring%20AI-1.0.0-6DB33F?logo=spring&logoColor=white)]()
[![Spring AI Alibaba](https://img.shields.io/badge/Spring%20AI%20Alibaba-1.0.0.2-FF6A00)]()
[![License](https://img.shields.io/badge/License-MIT-blue)]()

---

## 目录

- [项目简介](#项目简介)
- [功能特性](#功能特性)
- [技术栈](#技术栈)
- [架构与工作流程](#架构与工作流程)
- [快速开始](#快速开始)
- [接口说明](#接口说明)
- [配置说明](#配置说明)
- [优化方向](#优化方向)

---

## 项目简介

**AI-Ops** 是一个面向运维场景的智能问答系统。它以运维故障编码规范（如 `ops.txt` 中的错误码及解释）作为知识库，通过以下流程回答用户的故障排查问题：

1. 启动时将知识库文本切分并向量化，写入 **Redis 向量存储**；
2. 用户提问时，系统先做**向量检索**召回相关片段；
3. 将召回内容作为上下文注入大模型（DashScope / 通义千问），以**流式**输出答案；
4. 借助 Redis 保存**多轮会话记忆**，支持上下文连续的追问。

默认接口 `GET /aiops?msg=...` 会以运维工程师的视角，按召回到的故障编码给出解释，找不到相关信息则明确回复。

---

## 功能特性

- ✅ 基于 **RAG（Retrieval-Augmented Generation）** 的知识库问答
- ✅ **流式输出**（`Flux<String>` + SSE），响应更及时
- ✅ **Redis 向量库**持久化知识库，支持 schema 自动初始化
- ✅ 知识库**去重加载**（MD5 幂等，避免重复灌库）
- ✅ 多模型 Bean 配置（`deepseek` / `qwen`），可按需切换
- ✅ **会话记忆**（RedisChatMemory + 消息窗口，最多保留 10 条上下文）
- ✅ 配置与代码分离，密钥通过环境变量注入

---

## 技术栈

| 类别 | 技术 |
| --- | --- |
| 语言 / 运行时 | Java 21 |
| 框架 | Spring Boot 3.5.5、Spring AI 1.0.0 |
| 模型接入 | Spring AI Alibaba（DashScope 百炼平台） |
| 向量库 / 缓存 | Redis（Redis Vector Store + Redis Stack） |
| 工具库 | Lombok、Hutool、Jedis |
| 构建 | Maven |

---

## 架构与工作流程

```
┌──────────────┐   HTTP (SSE 流式)    ┌─────────────────────────────┐
│   客户端 / 前端 │ ──────────────────▶ │  RagController  /aiops?msg=  │
└──────────────┘                       └──────────────┬──────────────┘
                                                      │
                                    ┌─────────────────▼──────────────────┐
                                    │   RetrievalAugmentationAdvisor     │
                                    │   (VectorStoreDocumentRetriever)    │
                                    └─────────────────┬──────────────────┘
                                                      │ 向量检索召回
                                            ┌─────────▼─────────┐
                                            │  Redis Vector Store │
                                            └─────────▲─────────┘
                                                      │ 启动时灌库
                                    ┌─────────────────┴──────────────────┐
                                    │  InitVectorDatabaseConfig          │
                                    │  (ops.txt → 切分 → 向量化 → 去重写入)│
                                    └────────────────────────────────────┘
                                                      │
                                    ┌─────────────────▼──────────────────┐
                                    │  ChatClient (qwenChatClient)        │
                                    │  + MessageChatMemoryAdvisor         │
                                    │  + system prompt（运维工程师人设）    │
                                    └─────────────────┬──────────────────┘
                                                      │ 流式内容
                                              ┌───────▼────────┐
                                              │  DashScope LLM  │
                                              └────────────────┘
```

**核心组件**

| 类 | 职责 |
| --- | --- |
| `AIOpsApplication` | Spring Boot 启动入口 |
| `RagController` | 对外 REST 接口，装配 RAG Advisor 并流式返回 |
| `SaaLLMConfig` | 配置 `deepseek` / `qwen` 两个 ChatModel 及对应 ChatClient |
| `InitVectorDatabaseConfig` | 启动时读取 `ops.txt`，切分、向量化、去重灌库 |
| `RedisMemoryConfig` | 构建 RedisChatMemoryRepository，提供多轮会话记忆 |

---

## 快速开始

### 1. 前置条件

- JDK 21
- Maven 3.8+
- 一个支持向量检索的 Redis 实例（**Redis Stack** / 带 `RedisSearch` 模块），默认连接 `localhost:6379`
- 阿里云百炼（DashScope）平台的 API Key

### 2. 配置环境变量（密钥不入库）

本项目密钥已改为从环境变量读取，**请勿**将真实 Key 写回 `application.yaml`。

**Linux / macOS：**

```bash
export DASHSCOPE_API_KEY=你的api-key
export REDIS_HOST=localhost
export REDIS_PORT=6379
export REDIS_PASSWORD=你的redis密码
```

**Windows（PowerShell）：**

```powershell
$env:DASHSCOPE_API_KEY="你的api-key"
$env:REDIS_HOST="localhost"
$env:REDIS_PASSWORD="你的redis密码"
```

> 也可以复制 `.env.example` 为 `.env` 参考填写（`.env` 已被 `.gitignore` 忽略，不会提交）。

### 3. 准备知识库

将运维故障编码 / 手册内容放入 `src/main/resources/ops.txt`，每行一条「错误码 + 解释」。

### 4. 运行

```bash
mvn spring-boot:run
```

服务默认监听 `8001` 端口。

---

## 接口说明

### `GET /aiops`

- **参数**：`msg`（必填，用户问题）
- **返回**：`text/event-stream` 流式文本

**示例：**

```bash
curl -N "http://localhost:8001/aiops?msg=A0101%20是什么故障"
```

---

## 配置说明

以下配置均支持环境变量覆盖，真实密钥不要提交到仓库：

| 配置项 | 环境变量 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `spring.ai.dashscope.api-key` | `DASHSCOPE_API_KEY` | 空 | DashScope API Key（必填） |
| `spring.ai.dashscope.chat.options.model` | - | `qwen-plus` | 默认对话模型 |
| `spring.ai.dashscope.embedding.options.model` | - | `text-embedding-v3` | 向量化模型 |
| `spring.data.redis.host` | `REDIS_HOST` | `localhost` | Redis 地址 |
| `spring.data.redis.port` | `REDIS_PORT` | `6379` | Redis 端口 |
| `spring.data.redis.password` | `REDIS_PASSWORD` | 空 | Redis 密码 |
| `spring.data.redis.username` | `REDIS_USERNAME` | `default` | Redis 用户名 |

---

## 优化方向

> 以下为可落地的改进方向，按优先级从「安全/正确性」到「能力扩展」排列。

### 一、安全与密钥管理（最高优先级）

1. **密钥托管**：接入配置中心 / 密钥管理服务（如 Nacos、Spring Cloud Config、Vault、KMS），彻底移除环境变量明文传递。
2. **密钥轮换与权限最小化**：DashScope Key 与 Redis 密码定期轮换，Redis 账号只授予所需权限，避免使用 `default` 高权限账号。
3. **接口鉴权与限流**：为 `/aiops` 增加认证（API Token / OAuth2）与限流（如 Bucket4j、网关层限流），防止 Key 被盗刷。
4. **输入安全**：对用户输入做脱敏与长度限制，防止 Prompt 注入与异常大请求拖垮服务。

### 二、RAG 检索质量

1. **文档切分优化**：当前 `TokenTextSplitter` 为固定策略，可改为按语义切分（`DocumentMetadataAdvisor`、结构感知切分），避免一条错误码被切断。
2. **混合检索（Hybrid Search）**：向量检索 + 关键词/全文检索多路召回，再用 RRF（Reciprocal Rank Fusion）融合，提升错误码这类精确匹配场景的召回率。
3. **重排序（Rerank）**：召回后接入 Rerank 模型（如 bge-reranker），进一步精排上下文。
4. **Query 改写 / 扩展**：用户口语化提问先做改写或 HyDE（假设文档），提升与知识库的语义对齐度。
5. **知识库元数据治理**：为每条错误码附加分类（一级/二级错误码、所属系统）等元数据，支持**过滤检索**（如按系统过滤）。
6. **召回评测**：建立评测集（问题-标准答案），量化 `recall@k`、`MRR`、回答准确率，指导调参。

### 三、模型与 Prompt 优化

1. **模型分层**：简单兜底/问答用轻量模型（`qwen-plus`），复杂推理用更强模型，按场景路由。
2. **Prompt 工程化**：将 `systemPrompt` 抽离到配置或模板（StringTemplate），支持多场景（故障排查、告警解释、变更建议）切换。
3. **结构化输出**：要求模型返回 JSON（含引用来源、置信度），便于前端渲染与引用溯源。
4. **引用溯源**：返回答案时附带命中的源错误码片段，增强可信度与可解释性。

### 四、性能与稳定性

1. **缓存**：对高频问题做结果缓存（Redis / Caffeine），命中直接返回，降低模型调用成本。
2. **连接池与异步**：合理配置 Redis 连接池；接口已流式，可进一步做背压与超时控制。
3. **灌库异步化**：启动灌库改为异步任务 + 状态检查，避免阻塞应用启动。
4. **可观测性**：接入 Micrometer + Prometheus + 日志埋点，监控模型调用耗时、Token 消耗、向量检索 P99。

### 五、功能扩展

1. **知识库管理**：提供上传/更新文档的接口，动态增删知识库，替代静态 `ops.txt`。
2. **多知识库 / 多租户**：按业务域或租户隔离索引与命名空间。
3. **会话管理**：持久化完整会话历史，支持会话列表、清空、导出。
4. **前端界面**：搭建 Web 聊天界面（支持 SSE 流式渲染、Markdown、引用高亮）。
5. **告警联动**：对接监控告警源，自动将告警注入知识库或触发诊断流程。

### 六、工程化与交付

1. **测试**：补充单元测试与集成测试（Testcontainers 拉起 Redis Stack 做端到端 RAG 测试）。
2. **容器化与 CI/CD**：编写 Dockerfile / docker-compose（含 Redis Stack），接入 CI 自动构建与发布。
3. **配置多环境**：使用 Spring Profile（`application-dev/prod.yaml`）区分环境，密钥由部署环境注入。
4. **版本治理**：统一升级 Spring Boot / Spring AI 版本，关注兼容性。


