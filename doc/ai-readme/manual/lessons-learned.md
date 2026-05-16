# 历史经验

> AI 与新成员写代码前先看这里，避免重复踩坑。

## 踩坑记录

<!-- TODO: 问题 -> 原因 -> 方案 -->

| 问题 | 原因 | 方案 |
| --- | --- | --- |
| <!-- TODO --> | <!-- TODO --> | <!-- TODO --> |

## 已从代码中观察到的风险点

| 风险点 | 说明 |
| --- | --- |
| 内存状态 | `ArticleAgentService` 使用 `ConcurrentHashMap` 保存任务，应用重启后状态丢失 |
| Pexels 依赖 | Pexels API 失败时会降级到 Picsum，但业务上是否允许随机图需要人工确认 |
| LLM JSON 输出 | 部分 Agent 依赖结构化输出或 JSON 解析，提示词和模型输出稳定性需要持续验证 |
| 静态页面 Markdown | 前端做了轻量 Markdown 渲染，不等同于完整 Markdown 引擎 |

## 经验沉淀流程

```mermaid
flowchart LR
    Problem[问题] --> Cause[原因]
    Cause --> Fix[方案]
    Fix --> Rule[规则]
```
