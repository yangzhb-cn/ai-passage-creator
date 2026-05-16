# AI README - Codex 项目上下文入口

## 项目总览

ai-passage-creator 是一个 Spring Boot + AgentScope Java 的 AI 文章生成实验项目，当前聚焦于后端链路：根据选题和风格生成标题、大纲、正文、配图需求、真实图片和最终图文内容，并提供 SSE 流式验证页面。

```mermaid
flowchart LR
    Browser[静态验证页] --> Controller[ArticleController]
    Controller --> Service[ArticleAgentService]
    Service --> Orchestrator[ArticleAgentOrchestrator]
    Orchestrator --> Agents[AgentScope Agents]
    Orchestrator --> Pexels[Pexels 图片检索]
```

## 生成信息

- 生成时间：2026-05-16 14:06
- 生成分支：master

## 快速导航

### AI 生成文档（generated/）

- [x] [项目结构](./generated/project-structure.md) - 目录树、模块划分；了解代码组织时使用 (2026-05-16 14:06)
- [x] [技术架构](./generated/architecture.md) - 分层架构、技术栈；了解技术选型时使用 (2026-05-16 14:06)
- [x] [开发指南](./generated/development-guide.md) - 环境搭建、构建/启动命令；上手时使用 (2026-05-16 14:06)
- [x] [核心流程](./generated/core-flows.md) - 主要业务调用链；理解系统时使用 (2026-05-16 14:06)

### 人工维护文档（manual/）

- [ ] [业务知识](./manual/business-knowledge.md) - 项目背景、领域术语、业务规则
- [ ] [历史经验](./manual/lessons-learned.md) - 踩坑记录；写代码前必读

完成一份 generated/ 后，把对应行的 `[ ]` 改为 `[x]` 并追加时间戳。
