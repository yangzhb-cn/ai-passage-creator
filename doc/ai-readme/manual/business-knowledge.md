# 业务知识

## 项目背景

<!-- TODO: 一句话描述项目 + 解决什么问题 + 服务谁 -->

## 领域术语

| 术语 | 代码名 | 业务含义 |
| --- | --- | --- |
| 文章生成任务 | `ArticleState` | <!-- TODO: 补充任务生命周期的业务含义 --> |
| 标题方案 | `TitleOption` | <!-- TODO: 补充主标题、副标题、推荐理由的业务标准 --> |
| 大纲 | `ArticleOutline` | <!-- TODO: 补充大纲章节粒度和审核规则 --> |
| 配图需求 | `ImageRequirement` | <!-- TODO: 补充配图数量、图片类型、关键词要求 --> |
| 图文合并 | `MergeContentResult` | <!-- TODO: 补充最终 Markdown 内容的业务要求 --> |

## 核心业务规则

<!-- TODO: 状态流转 / 计算规则 / 限制条件 -->

## 业务关系图

```mermaid
flowchart LR
    User[用户] --> Topic[文章选题]
    Topic --> AgentFlow[多 Agent 生成流程]
    AgentFlow --> Article[图文文章]
    Article --> Value[内容生产效率]
```
