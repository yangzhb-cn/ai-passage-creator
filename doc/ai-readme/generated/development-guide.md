# 开发指南

<!-- AI生成，可根据团队规范更新 -->

## 环境准备

| 工具 | 版本 |
| --- | --- |
| JDK | 21 |
| Maven | 使用本机 Maven；项目由 `pom.xml` 管理 |
| Spring Boot | 3.5.9 |
| AgentScope Java | 1.0.12 |

## 常用命令

| 操作 | 命令 |
| --- | --- |
| 安装依赖 | `mvn dependency:resolve` |
| 本地启动 | `mvn spring-boot:run` |
| 构建打包 | `mvn package` |
| 运行测试 | `mvn test` |
| 复制静态资源 | `mvn resources:resources` |
| 代码检查 | `<!-- TODO: 当前未看到单独的 lint/checkstyle 命令 -->` |

## 配置文件清单

| 文件 | 作用 |
| --- | --- |
| `pom.xml` | Maven 依赖、Java 版本、插件配置 |
| `src/main/resources/application.yml` | Spring 应用名、端口、`.env` 导入、AgentScope/DeepSeek/Pexels 配置 |
| `.env` | 本地环境变量；当前由 `spring.config.import: optional:file:.env[.properties]` 读取 |
| `.gitignore` | 忽略构建产物、IDE 文件、`.env` 等 |

## `.env` 示例

不要提交真实密钥。当前代码会读取下面这些键：

```properties
DEEPSEEK_API_KEY=your_deepseek_api_key
DEEPSEEK_BASE_URL=https://api.deepseek.com
DEEPSEEK_MODEL=your_model_name
PEXELS_API_KEY=your_pexels_api_key
```

`DEEPSEEK_API_KEY` 缺失时，`ModelConfig` 会在启动阶段抛出异常。`PEXELS_API_KEY` 缺失时，Pexels 搜图会失败；`PexelsImageGenerator` 有 Picsum 兜底逻辑。

## 开发循环

```mermaid
flowchart LR
    Env[配置 .env] --> Start[启动 mvn spring-boot:run]
    Start --> Browser[访问 http://localhost:8081/]
    Browser --> Curl[用 curl 验证接口]
    Curl --> Test[运行 mvn test]
    Test --> Adjust[修改代码]
    Adjust --> Start
```

## 本地访问入口

| 入口 | 用途 |
| --- | --- |
| `http://localhost:8081/` | 静态 HTML/CSS/JS 验证页面 |
| `POST /api/articles/create` | 开发阶段快速创建完整文章；当前代码中标题和大纲使用固定测试数据 |
| `POST /api/articles/create/stream` | 完整文章生成 SSE 流式接口 |
| `POST /api/articles/create/text-stream` | 纯文本正文流式输出，只执行到正文阶段 |
| `POST /api/articles/titles` | 阶段 1：生成标题方案 |
| `POST /api/articles/outline` | 阶段 2：选择标题并生成大纲 |
| `POST /api/articles/content` | 阶段 3：生成正文 |
| `POST /api/articles/content/stream` | 阶段 3：流式生成正文 |
| `POST /api/articles/images/analyze` | 阶段 4：分析配图需求 |
| `POST /api/articles/images/generate` | 阶段 5：生成真实配图 |
| `POST /api/articles/content/merge` | 阶段 6：合并图文 |
| `GET /api/articles/{taskId}` | 查询内存中的任务状态 |
| `GET /api/articles/images/pexels/test?keywords=...` | 测试 Pexels 图片搜索 |

## curl 验证示例

完整 SSE：

```bash
curl -N -X POST http://localhost:8081/api/articles/create/stream \
  -H "Content-Type: application/json" \
  -d '{"topic":"AI 如何改变普通人的工作方式","style":"科技风，通俗易懂，适合小红书读者"}'
```

快速同步创建：

```bash
curl -s -X POST http://localhost:8081/api/articles/create \
  -H "Content-Type: application/json" \
  -d '{"topic":"AI 如何改变普通人的工作方式","style":"科技风，通俗易懂"}' \
  | python3 -m json.tool --no-ensure-ascii
```

Pexels 测试：

```bash
curl "http://localhost:8081/api/articles/images/pexels/test?keywords=office%20ai"
```

## 调试与验证

```text
1. 启动后端：mvn spring-boot:run
2. 打开页面：http://localhost:8081/
3. 点击“开始生成”
4. 观察左侧各 Agent 流式输出和右侧 Markdown 预览
5. 后端日志关注 ArticleAgentOrchestrator、SseEmitterManager、PexelsImageGenerator
```

## 当前注意事项

- 当前没有数据库，任务状态存在内存中，重启后丢失。
- 当前没有独立前端工程，页面位于 `src/main/resources/static/`。
- 当前未看到测试用例文件，`mvn test` 主要验证编译和 Spring 测试框架基础流程。
- 如果修改静态资源但不重启应用，可执行 `mvn resources:resources` 将文件复制到 `target/classes/static/`。
