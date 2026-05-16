# 核心流程

<!-- AI生成，可根据团队规范更新 -->

> 提示：以下流程由 AI 从代码推断而来，请用户确认 P0/P1 是否就是团队认知中的核心。

## 流程清单

| 优先级 | 流程名 | 入口 | 备注 |
| --- | --- | --- | --- |
| P0 | 完整文章 SSE 流式生成 | `POST /api/articles/create/stream` | 标题、大纲、正文、配图分析、图片生成、图文合并 |
| P0 | 分阶段文章生成 | `/titles`、`/outline`、`/content`、`/images/analyze`、`/images/generate`、`/content/merge` | 依赖内存中的 `taskId -> ArticleState` |
| P1 | 快速同步创建 | `POST /api/articles/create` | 开发测试入口；当前标题和大纲使用固定测试数据 |
| P1 | 纯文本正文流 | `POST /api/articles/create/text-stream` | 只执行到正文阶段，不做配图和合并 |
| P1 | Pexels 图片搜索 | `GET /api/articles/images/pexels/test` | 直接测试图片检索服务 |

## 流程 1：完整文章 SSE 流式生成

```mermaid
sequenceDiagram
    participant Browser as 浏览器
    participant Controller as ArticleController
    participant SSE as SseEmitterManager
    participant Service as ArticleAgentService
    participant Graph as ArticleAgentOrchestrator
    participant Agents as AgentScope Agents
    participant Image as PexelsImageGenerator

    Browser->>Controller: POST /api/articles/create/stream
    Controller->>SSE: createEmitter(taskId)
    Controller-->>Browser: 返回 SseEmitter
    Controller->>Service: createArticleStream(...)
    Service->>SSE: phase CREATED
    Service->>Graph: executePhase1GenerateTitles(stream)
    Graph->>Agents: TitleGeneratorAgent
    Agents-->>SSE: title_stream
    Service->>Graph: executePhase2GenerateOutline(stream)
    Agents-->>SSE: outline_stream
    Service->>Graph: executePhase3GenerateContent(stream)
    Agents-->>SSE: content
    Service->>Graph: executePhase4AnalyzeImages(stream)
    Agents-->>SSE: image_analyze_stream
    Service->>Graph: executePhase5GenerateImages()
    Graph->>Image: Pexels/Picsum
    Service->>Graph: executePhase6MergeContent(stream)
    Agents-->>SSE: merge_stream
    Service-->>SSE: complete MergeContentResult
```

### 调用链

1. `ArticleController.createStream(...)`
2. `SseEmitterManager.createEmitter(taskId)`
3. 后台线程调用 `ArticleAgentService.createArticleStream(...)`
4. `ArticleAgentOrchestrator.executePhase1GenerateTitles(state, titleStreamHandler)`
5. `ArticleAgentOrchestrator.executePhase2GenerateOutline(state, outlineStreamHandler)`
6. `ArticleAgentOrchestrator.executePhase3GenerateContent(state, contentStreamHandler)`
7. `ArticleAgentOrchestrator.executePhase4AnalyzeImages(state, imageAnalyzeStreamHandler)`
8. `ArticleAgentOrchestrator.executePhase5GenerateImages(state)`
9. `ArticleAgentOrchestrator.executePhase6MergeContent(state, mergeStreamHandler)`
10. `SseEmitterManager.send(taskId, "complete", buildMergeContentResult(state))`

### SSE 事件

| 事件名 | 来源 | 内容 |
| --- | --- | --- |
| `phase` | `ArticleAgentService.sendEvent(...)` | 阶段变化和阶段结果 |
| `title_stream` | 标题 Agent 流式输出 | 标题 JSON 文本片段 |
| `outline_stream` | 大纲 Agent 流式输出 | 大纲 JSON 文本片段 |
| `content` | 正文 Agent 流式输出 | 正文文本片段 |
| `image_analyze_stream` | 配图分析 Agent 流式输出 | 配图需求 JSON 文本片段 |
| `merge_stream` | 图文合并 Agent 流式输出 | Markdown 图文内容片段 |
| `complete` | 控制器最终发送 | `MergeContentResult` |
| `error` | `SseEmitterManager.sendError(...)` | 异常消息 |

## 流程 2：分阶段文章生成

```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> TITLE_GENERATED: /titles
    TITLE_GENERATED --> OUTLINE_GENERATED: /outline
    OUTLINE_GENERATED --> CONTENT_GENERATED: /content
    CONTENT_GENERATED --> IMAGE_ANALYZED: /images/analyze
    IMAGE_ANALYZED --> IMAGE_GENERATED: /images/generate
    IMAGE_GENERATED --> MERGED: /content/merge
```

### 调用链

1. `POST /api/articles/titles` -> `ArticleAgentService.generateTitles(...)`
2. `POST /api/articles/outline` -> `ArticleAgentService.generateOutline(taskId, titleIndex)`
3. `POST /api/articles/content` -> `ArticleAgentService.generateContent(taskId)`
4. `POST /api/articles/images/analyze` -> `ArticleAgentService.analyzeImages(taskId)`
5. `POST /api/articles/images/generate` -> `ArticleAgentService.generateImages(taskId)`
6. `POST /api/articles/content/merge` -> `ArticleAgentService.mergeContent(taskId)`

### 关键分支

- `generateOutline` 允许在 `TITLE_GENERATED` 或 `OUTLINE_GENERATED` 阶段重新选择标题。
- 重新选择标题时会清空旧大纲和旧正文。
- 每个阶段通过 `checkPhase` 或 `checkPhaseIn` 限制调用顺序。
- 任务不存在时抛出 `NOT_FOUND_ERROR`。

## 流程 3：Pexels 配图与兜底

```mermaid
flowchart TD
    Req[ImageRequirement] --> Method{imageSource}
    Method -->|PEXELS 或未知默认| Search[PexelsService.searchImage]
    Search -->|成功返回 URL| Result[ImageResult: PEXELS]
    Search -->|异常或空 URL| Fallback[Picsum 随机图]
    Method -->|非 PEXELS| Fallback
    Fallback --> Result2[ImageResult: PICSUM]
```

### 调用链

1. `ArticleAgentOrchestrator.executePhase5GenerateImages(...)`
2. `buildPhase5Graph()`
3. `PexelsImageGenerator.apply(OverAllState)`
4. `PexelsImageGenerator.generateImage(ImageRequirement)`
5. `PexelsService.searchImage(keywords)`

### 关键分支

- `ImageMethodEnum.getByValue(...)` 找不到时使用默认 `PEXELS`。
- Pexels 搜图异常会被 `PexelsImageGenerator` 捕获并记录 warn 日志。
- URL 为空或异常时使用 `https://picsum.photos/1200/800?random=position`。

## 流程 4：静态页面消费 SSE

```mermaid
sequenceDiagram
    participant Page as static/app.js
    participant API as /api/articles/create/stream
    Page->>API: fetch POST
    API-->>Page: text/event-stream
    loop 每个 SSE block
        Page->>Page: handleSseBlock(block)
        Page->>Page: appendText 或 renderPreview
    end
```

### 调用链

1. 用户点击 `index.html` 的“开始生成”按钮。
2. `app.js` 调用 `fetch('/api/articles/create/stream', { method: 'POST' })`。
3. `readSseStream(response.body)` 使用 `ReadableStream.getReader()` 读取。
4. `handleSseBlock(block)` 根据 `event:` 路由。
5. `merge_stream` 会追加到 `mergeBuffer` 并实时渲染右侧 Markdown 预览。

### 关键分支

- `EventSource` 只支持 GET，因此当前页面使用 `fetch` 读取 POST SSE。
- 前端 `normalizeMarkdown(...)` 会修正模型输出的非标准图片 Markdown：`![说明]\n(url)`。
