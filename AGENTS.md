# AGENTS.md

## 项目概述

ai-passage-creator 是一个 Spring Boot + AgentScope Java 的 AI 文章生成实验项目，核心能力是根据选题和风格生成标题、大纲、正文、配图需求、真实图片和最终图文内容。

## 开发命令

- 安装依赖：`mvn dependency:resolve`
- 本地启动：`mvn spring-boot:run`
- 构建打包：`mvn package`
- 运行测试：`mvn test`
- 静态资源同步：`mvn resources:resources`

## 关键目录

- `src/main/java/com/yzb/controller/` - HTTP API 和 SSE 入口
- `src/main/java/com/yzb/service/` - 文章生成业务服务和图片服务
- `src/main/java/com/yzb/agent/` - AgentScope Agent、StateGraph 编排和节点
- `src/main/java/com/yzb/model/` - 请求、状态、返回结果和枚举
- `src/main/resources/static/` - 本地验证用 HTML/CSS/JS 页面
- `doc/ai-readme/` - AI/人类共用项目上下文文档

## 边界约束

- 当前没有 MySQL/Redis，任务状态存在 `ArticleAgentService` 的内存 `ConcurrentHashMap` 中。
- 不要提交 `.env` 或真实 API Key。
- 修改 LLM 输出结构时，同步检查对应 DTO、结构化输出解析和接口返回。
- 修改 SSE 事件名时，同步更新 `ArticleController`、`SseEmitterManager` 使用方和 `src/main/resources/static/app.js`。
- 修改静态资源后，如服务未重启，可运行 `mvn resources:resources` 同步到 `target/classes/static/`。
- 不确定的信息不要补全为事实，使用 `<!-- TODO -->` 标记并在交付时说明。

## Codex 上下文

详细项目上下文见 `doc/ai-readme/README.md`：

- 架构：`doc/ai-readme/generated/architecture.md`
- 流程：`doc/ai-readme/generated/core-flows.md`
- 开发指南：`doc/ai-readme/generated/development-guide.md`
- 业务（人工维护）：`doc/ai-readme/manual/business-knowledge.md`
- 踩坑（人工维护）：`doc/ai-readme/manual/lessons-learned.md`

执行任务前：

- 涉及架构、跨模块修改或不熟悉的目录时，先读对应 `doc/ai-readme/generated/` 文档。
- 涉及业务规则、术语、历史坑点时，先读对应 `doc/ai-readme/manual/` 文档。
- 维护本文件时，保留已有团队规则；优先只更新本节与 AI README 相关的导航。
