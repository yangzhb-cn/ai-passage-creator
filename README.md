# AI Passage Creator

AI Passage Creator 是一个基于 Spring Boot + AgentScope Java 的 AI 图文文章生成项目。当前版本先聚焦后端主链路：输入文章选题和风格后，依次生成标题、大纲、正文、配图需求、真实图片，并合并为最终 Markdown 图文内容。

项目当前适合用于学习和验证 AgentScope Java、StateGraph 编排、DeepSeek 调用、SSE 流式输出和 Pexels 配图检索。

## 当前能力

- 使用 DeepSeek 作为 OpenAI 兼容模型
- 使用 AgentScope Java 构建多个 ReActAgent
- 使用 StateGraph 分阶段编排文章生成流程
- 支持标题、大纲、正文、配图分析、图文合并 5 个 Agent
- 支持 AgentScope 流式输出，并通过 SSE 推送到浏览器
- 支持 Pexels 真实图片检索，失败时降级到 Picsum 随机图
- 提供原生 HTML/CSS/JS 验证页面
- 提供统一响应、异常处理和基础阶段状态管理

## 技术栈

| 类目 | 技术 |
| --- | --- |
| 语言 | Java 21 |
| 后端框架 | Spring Boot 3.5.9 |
| Agent 框架 | AgentScope Java 1.0.12 |
| 编排 | Spring AI Alibaba Agent Framework |
| 模型调用 | AgentScope `OpenAIChatModel` |
| LLM 服务 | DeepSeek |
| 图片服务 | Pexels API |
| HTTP 客户端 | OkHttp |
| 构建工具 | Maven |
| 本地验证页 | HTML + CSS + JavaScript |

## 核心流程

```mermaid
flowchart LR
    User[用户输入选题和风格] --> Title[标题 Agent]
    Title --> Outline[大纲 Agent]
    Outline --> Content[正文 Agent]
    Content --> ImageAnalyze[配图分析 Agent]
    ImageAnalyze --> ImageGenerate[Pexels 配图]
    ImageGenerate --> Merge[图文合并 Agent]
    Merge --> Result[Markdown 图文文章]
```

## 项目结构

```text
src/main/java/com/yzb/
├── agent/
│   ├── agents/                 # 标题、大纲、正文、配图分析、图文合并 Agent
│   ├── config/                 # DeepSeek 模型和 AgentScope Studio 配置
│   ├── node/                   # Pexels 图片生成节点
│   ├── support/                # Agent 流式调用公共封装
│   └── ArticleAgentOrchestrator.java
├── common/                     # 统一响应
├── config/                     # Pexels、Web MVC 配置
├── controller/                 # HTTP API 和 SSE 接口
├── exception/                  # 统一异常处理
├── manager/                    # SSE 连接管理
├── model/                      # DTO 和枚举
└── service/                    # 文章生成服务和图片服务

src/main/resources/
├── application.yml
└── static/                     # 原生前端验证页
```

更多 AI 项目上下文见 [doc/ai-readme/README.md](doc/ai-readme/README.md)。

## 环境准备

需要：

- JDK 21
- Maven
- DeepSeek API Key
- Pexels API Key，可选；未配置时图片会降级

在项目根目录创建 `.env`：

```properties
DEEPSEEK_API_KEY=your_deepseek_api_key
DEEPSEEK_BASE_URL=https://api.deepseek.com
DEEPSEEK_MODEL=your_model_name
PEXELS_API_KEY=your_pexels_api_key
```

`DEEPSEEK_API_KEY` 是必填项。`.env` 已被 `.gitignore` 忽略，不要提交真实密钥。

## 启动项目

```bash
mvn spring-boot:run
```

默认端口：

```text
http://localhost:8081
```

打开验证页面：

```text
http://localhost:8081/
```

## 常用接口

### 完整流式生成

```bash
curl -N -X POST http://localhost:8081/api/articles/create/stream \
  -H "Content-Type: application/json" \
  -d '{"topic":"AI 如何改变普通人的工作方式","style":"科技风，通俗易懂，适合小红书读者"}'
```

### 快速同步生成

```bash
curl -s -X POST http://localhost:8081/api/articles/create \
  -H "Content-Type: application/json" \
  -d '{"topic":"AI 如何改变普通人的工作方式","style":"科技风，通俗易懂"}' \
  | python3 -m json.tool --no-ensure-ascii
```

### 分阶段接口

| 阶段 | 接口 |
| --- | --- |
| 生成标题 | `POST /api/articles/titles` |
| 选择标题并生成大纲 | `POST /api/articles/outline` |
| 生成正文 | `POST /api/articles/content` |
| 流式生成正文 | `POST /api/articles/content/stream` |
| 分析配图需求 | `POST /api/articles/images/analyze` |
| 生成图片 | `POST /api/articles/images/generate` |
| 合并图文 | `POST /api/articles/content/merge` |
| 查询任务状态 | `GET /api/articles/{taskId}` |

## 验证命令

```bash
mvn test
```

如果只修改了 `src/main/resources/static/` 下的静态页面，并且不想重启服务，可以执行：

```bash
mvn resources:resources
```

## 当前限制

- 当前没有 MySQL / Redis，任务状态保存在内存 `ConcurrentHashMap` 中，应用重启后会丢失。
- 当前前端只是验证页面，不是正式前端工程。
- 当前 `/api/articles/create` 是开发测试入口，标题和大纲使用固定测试数据，方便快速验证后续正文、配图和合并功能。
- 当前配图策略只有 Pexels 和 Picsum 兜底。
- 当前还没有用户系统、权限、文章列表、持久化任务、Agent 执行日志和后台异步任务服务。

## 后续计划

- 接入 MySQL，保存文章任务和生成结果
- 将内存状态改为数据库任务状态
- 增加正式异步任务模型：创建任务、后台执行、SSE 监听进度
- 增加 Agent 执行日志和 AOP 记录
- 扩展配图策略，例如 Mermaid、Iconify、SVG、AI 生图
- 建设正式前端工程

