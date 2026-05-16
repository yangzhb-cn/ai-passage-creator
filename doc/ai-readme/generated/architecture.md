# 技术架构

<!-- AI生成，可根据团队规范更新 -->

## 架构总览

```mermaid
flowchart TD
    UI[静态 HTML/CSS/JS 验证页] --> API[ArticleController]
    API --> SSE[SseEmitterManager]
    API --> AppService[ArticleAgentService]
    AppService --> Memory[(ConcurrentHashMap 任务状态)]
    AppService --> Graph[ArticleAgentOrchestrator]
    Graph --> Title[TitleGeneratorAgent]
    Graph --> Outline[OutlineGeneratorAgent]
    Graph --> Content[ContentGeneratorAgent]
    Graph --> ImageAI[ImageAnalyzerAgent]
    Graph --> PexelsNode[PexelsImageGenerator]
    Graph --> Merger[ContentMergerAgent]
    PexelsNode --> PexelsService[PexelsService]
    PexelsService --> PexelsAPI[Pexels API]
    Title --> Model[DeepSeek via OpenAIChatModel]
    Outline --> Model
    Content --> Model
    ImageAI --> Model
    Merger --> Model
```

## 分层说明

| 分层 | 职责 | 主要类/文件 |
| --- | --- | --- |
| 表现层 | 提供静态验证页面和 HTTP/SSE API | `resources/static/index.html`, `ArticleController.java` |
| 控制器层 | 参数入口、SSE 创建、接口返回统一包装 | `ArticleController.java` |
| 业务服务层 | 维护任务状态、控制阶段顺序、构造阶段响应 | `ArticleAgentService.java` |
| 编排层 | 使用 Spring AI Alibaba `StateGraph` 组织每个阶段节点 | `ArticleAgentOrchestrator.java` |
| Agent 层 | 调用 AgentScope `ReActAgent` 完成 LLM 任务 | `agent/agents/*.java` |
| 流式支持层 | 统一封装 AgentScope `agent.stream(...)` 事件处理 | `AgentStreamRunner.java` |
| 图片层 | Pexels 搜图和 Picsum 兜底 | `PexelsImageGenerator.java`, `PexelsService.java` |
| 模型与状态层 | DTO、枚举、阶段状态 | `ArticleState.java`, `ArticlePhaseEnum.java` |
| 异常层 | 统一异常、错误码和参数校验工具 | `GlobalExceptionHandler.java`, `ThrowUtils.java` |

## 技术栈

| 类目 | 技术 | 版本 | 用途 |
| --- | --- | --- | --- |
| 语言/运行时 | Java | 21 | 后端开发语言 |
| 主框架 | Spring Boot | 3.5.9 | Web、配置、Bean 管理 |
| Web | Spring MVC | 随 Spring Boot | REST API、SSE、静态资源 |
| Agent 框架 | AgentScope Java | 1.0.12 | `ReActAgent`、结构化输出、流式输出、Studio |
| 编排 | Spring AI Alibaba Agent Framework | 1.1.0.0-RC2 | `StateGraph` 分阶段节点编排 |
| LLM 兼容模型 | `OpenAIChatModel` | AgentScope 提供 | 通过 DeepSeek base-url/api-key/model-name 调用 |
| HTTP 客户端 | OkHttp | 4.12.0 | 调用 Pexels API |
| 实时观测 | AgentScope Studio | 配置项启用 | Studio 运行观测 |
| 测试框架 | spring-boot-starter-test | 随 Spring Boot | 当前未看到测试源文件 |
| 构建工具 | Maven | `pom.xml` | 依赖管理、启动、测试 |
| 代码生成 | Lombok | 1.18.36 | `@Data`, `@Slf4j`, `@Getter` |

## 配置模型

```mermaid
flowchart LR
    Env[.env] --> AppYml[application.yml]
    AppYml --> ModelConfig[ModelConfig]
    AppYml --> PexelsConfig[PexelsConfig]
    ModelConfig --> DeepSeek[OpenAIChatModel/DeepSeek]
    PexelsConfig --> PexelsService[PexelsService]
```

| 配置键 | 来源 | 用途 |
| --- | --- | --- |
| `DEEPSEEK_API_KEY` | `.env` | DeepSeek API Key；缺失时 `ModelConfig` 启动失败 |
| `DEEPSEEK_BASE_URL` | `.env` | DeepSeek OpenAI 兼容接口地址 |
| `DEEPSEEK_MODEL` | `.env` | 使用的模型名 |
| `PEXELS_API_KEY` | `.env` | Pexels 图片检索 Key；未配置时 Pexels 搜图会失败 |
| `agentscope.studio.enabled` | `application.yml` | 是否启用 Studio 配置 |
| `server.port` | `application.yml` | 当前端口为 `8081` |

## 状态与持久化

当前代码中任务状态由 `ArticleAgentService` 的 `ConcurrentHashMap<String, ArticleState>` 保存。

```text
taskId -> ArticleState
```

这意味着：

- 应用重启后任务状态丢失。
- 当前未看到 MySQL、Redis、Mapper、Entity 或 SQL 配置。
- 当前适合本地验证，不适合作为长期任务存储。
