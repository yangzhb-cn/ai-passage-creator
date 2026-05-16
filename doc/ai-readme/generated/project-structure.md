# 项目结构

<!-- AI生成，可根据团队规范更新 -->

## 目录树

```text
ai-passage-creator/
├── pom.xml
├── src/
│   └── main/
│       ├── java/com/yzb/
│       │   ├── AiPassageCreatorApplication.java
│       │   ├── agent/
│       │   │   ├── ArticleAgentOrchestrator.java
│       │   │   ├── agents/
│       │   │   ├── config/
│       │   │   ├── node/
│       │   │   └── support/
│       │   ├── common/
│       │   ├── config/
│       │   ├── controller/
│       │   ├── exception/
│       │   ├── manager/
│       │   ├── model/
│       │   │   ├── dto/
│       │   │   └── enums/
│       │   └── service/
│       └── resources/
│           ├── application.yml
│           └── static/
│               ├── index.html
│               ├── styles.css
│               └── app.js
└── doc/
    └── ai-readme/
```

## 模块职责

| 目录 | 职责 | 关键文件 |
| --- | --- | --- |
| `src/main/java/com/yzb/` | Spring Boot 应用根包 | `AiPassageCreatorApplication.java` |
| `agent/` | AgentScope 智能体、编排和节点 | `ArticleAgentOrchestrator.java` |
| `agent/agents/` | 标题、大纲、正文、配图分析、图文合并 Agent | `TitleGeneratorAgent.java`, `ContentMergerAgent.java` |
| `agent/config/` | DeepSeek 模型和 AgentScope Studio 配置 | `ModelConfig.java`, `StudioConfig.java` |
| `agent/node/` | 非 LLM 节点，目前是 Pexels 图片检索节点 | `PexelsImageGenerator.java` |
| `agent/support/` | AgentScope 流式调用公共封装 | `AgentStreamRunner.java` |
| `controller/` | HTTP API 和 SSE 入口 | `ArticleController.java` |
| `service/` | 文章生成业务服务和图片服务 | `ArticleAgentService.java`, `PexelsService.java` |
| `manager/` | SSE 连接管理 | `SseEmitterManager.java` |
| `model/dto/` | 请求、状态、阶段返回结果、结构化输出 DTO | `ArticleState.java`, `ArticleCreationResult.java` |
| `model/enums/` | 文章阶段和图片来源枚举 | `ArticlePhaseEnum.java`, `ImageMethodEnum.java` |
| `exception/` | 统一异常和错误码 | `GlobalExceptionHandler.java`, `ThrowUtils.java` |
| `resources/static/` | 原生 HTML/CSS/JS 验证页面 | `index.html`, `app.js` |

## 当前缺口

| 区域 | 当前状态 |
| --- | --- |
| `src/test/` | 未看到测试源文件 |
| 数据库层 | 未看到 Mapper、Entity、SQL 或数据源配置 |
| 前端工程 | 未看到独立前端项目；当前是 Spring Boot 静态资源验证页 |
| 部署脚本 | 未看到 Docker、启动脚本或 CI 配置 |

## 模块依赖关系

```mermaid
flowchart LR
    Static[resources/static] --> Controller[controller]
    Controller --> Service[service]
    Service --> Orchestrator[agent/ArticleAgentOrchestrator]
    Orchestrator --> Agents[agent/agents]
    Orchestrator --> Node[agent/node]
    Agents --> Support[agent/support]
    Node --> ImageService[service/image]
    Service --> Model[model/dto + model/enums]
    Controller --> Manager[manager/SseEmitterManager]
```
