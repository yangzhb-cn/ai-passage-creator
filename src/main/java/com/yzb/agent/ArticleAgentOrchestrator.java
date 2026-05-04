package com.yzb.agent;

import com.alibaba.cloud.ai.graph.*;
import com.alibaba.cloud.ai.graph.exception.GraphStateException;
import com.alibaba.cloud.ai.graph.state.strategy.ReplaceStrategy;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yzb.agent.agents.ContentGeneratorAgent;
import com.yzb.agent.agents.ImageAnalyzerAgent;
import com.yzb.agent.agents.OutlineGeneratorAgent;
import com.yzb.agent.agents.TitleGeneratorAgent;
import com.yzb.agent.agents.ContentMergerAgent;
import com.yzb.agent.node.PexelsImageGenerator;
import com.yzb.model.dto.article.*;
import com.yzb.model.dto.image.ImageRequirement;
import com.yzb.model.dto.image.ImageResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

import static com.alibaba.cloud.ai.graph.StateGraph.END;
import static com.alibaba.cloud.ai.graph.StateGraph.START;
import static com.alibaba.cloud.ai.graph.action.AsyncNodeAction.node_async;

/**
 * @author yangzhibin
 * @date 2026/5/2 19:19
 * @description 编排器只定义流程图，不写节点业务逻辑
 */
@Slf4j
@Component
public class ArticleAgentOrchestrator {

    private static final String KEY_TOPIC = "topic";
    private static final String KEY_STYLE = "style";
    private static final String KEY_TITLES = "titles";
    private static final String KEY_SELECTED_TITLE = "selectedTitle";
    private static final String KEY_OUTLINE = "outline";
    private static final String KEY_CONTENT = "content";
    private static final String KEY_IMAGE_REQUIREMENTS = "imageRequirements";
    private static final String KEY_IMAGES = "images";
    private static final String KEY_FULL_CONTENT = "fullContent";

    private final TitleGeneratorAgent titleGeneratorAgent;
    private final OutlineGeneratorAgent outlineGeneratorAgent;
    private final ContentGeneratorAgent contentGeneratorAgent;
    private final ImageAnalyzerAgent imageAnalyzerAgent;
    private final PexelsImageGenerator pexelsImageGenerator;
    private final ContentMergerAgent contentMergerAgent;


    private final ObjectMapper objectMapper;

    public ArticleAgentOrchestrator(TitleGeneratorAgent titleGeneratorAgent,
                                    OutlineGeneratorAgent outlineGeneratorAgent,
                                    ContentGeneratorAgent contentGeneratorAgent,
                                    ImageAnalyzerAgent imageAnalyzerAgent,
                                    PexelsImageGenerator pexelsImageGenerator,
                                    ContentMergerAgent contentMergerAgent,
                                    ObjectMapper objectMapper) {
        this.titleGeneratorAgent = titleGeneratorAgent;
        this.outlineGeneratorAgent = outlineGeneratorAgent;
        this.contentGeneratorAgent = contentGeneratorAgent;
        this.imageAnalyzerAgent = imageAnalyzerAgent;
        this.pexelsImageGenerator = pexelsImageGenerator;
        this.contentMergerAgent = contentMergerAgent;
        this.objectMapper = objectMapper;
    }

    /**
     * 执行文章生成流程：标题 -> 大纲 -> 正文。
     */
    public ArticleCreationResult createArticle(ArticleState articleState) {
        long start = System.currentTimeMillis();

        executePhase1GenerateTitles(articleState);
        executePhase2GenerateOutline(articleState);
        executePhase3GenerateContent(articleState);

        ArticleCreationResult articleCreationResult = buildResult(articleState);

        log.info("文章 StateGraph 编排完成, durationMs={}",
                System.currentTimeMillis() - start);

        return articleCreationResult;
    }

    /**
     * 根据当前文章状态构造接口返回结果。
     */
    public ArticleCreationResult buildResult(ArticleState articleState) {
        List<AgentStep> steps = List.of(
                new AgentStep(
                        "title_generator",
                        Map.of(
                                KEY_TOPIC, articleState.getTopic(),
                                KEY_STYLE, articleState.getStyle()
                        ),
                        Map.of(
                                KEY_TITLES, articleState.getTitleOptions()
                        )
                ),
                new AgentStep(
                        "outline_generator",
                        Map.of(
                                KEY_TOPIC, articleState.getTopic(),
                                KEY_STYLE, articleState.getStyle(),
                                KEY_TITLES, articleState.getTitleOptions(),
                                "selectedTitle", articleState.getSelectedTitle()
                        ),
                        Map.of(
                                KEY_OUTLINE, articleState.getOutline()
                        )
                ),
                new AgentStep(
                        "content_generator",
                        Map.of(
                                KEY_TOPIC, articleState.getTopic(),
                                KEY_STYLE, articleState.getStyle(),
                                "selectedTitle", articleState.getSelectedTitle(),
                                KEY_OUTLINE, articleState.getOutline()
                        ),
                        Map.of(
                                KEY_CONTENT, articleState.getContent()
                        )
                ),
                new AgentStep(
                        "image_analyzer",
                        Map.of(
                                KEY_CONTENT, articleState.getContent()
                        ),
                        Map.of(
                                KEY_IMAGE_REQUIREMENTS, articleState.getImageRequirements()
                        )
                ),
                new AgentStep(
                        "pexels_image_generator",
                        Map.of(
                                KEY_IMAGE_REQUIREMENTS, articleState.getImageRequirements()
                        ),
                        Map.of(
                                KEY_IMAGES, articleState.getImages()
                        )
                ),
                new AgentStep(
                        "content_merger",
                        Map.of(
                                KEY_CONTENT, articleState.getContent(),
                                KEY_IMAGES, articleState.getImages()
                        ),
                        Map.of(
                                KEY_FULL_CONTENT, articleState.getFullContent()
                        )
                )
        );

        return new ArticleCreationResult(
                articleState.getTopic(),
                articleState.getStyle(),
                articleState.getPhase(),
                steps,
                articleState.getTitleOptions(),
                articleState.getOutline(),
                articleState.getContent(),
                articleState.getImageRequirements(),
                articleState.getImages(),
                articleState.getFullContent()
        );
    }


    /**
     * 阶段1：生成标题方案。
     */
    public void executePhase1GenerateTitles(ArticleState articleState) {
        log.info("阶段1：开始生成标题, taskId={}", articleState.getTaskId());

        try {
            StateGraph graph = buildPhase1Graph();
            CompiledGraph compiledGraph = graph.compile();

            Map<String, Object> inputs = new HashMap<>();
            inputs.put(KEY_TOPIC, articleState.getTopic());
            inputs.put(KEY_STYLE, articleState.getStyle());

            Optional<OverAllState> result = compiledGraph.invoke(inputs);
            if (result.isEmpty()) {
                throw new IllegalStateException("标题生成失败：没有返回结果");
            }

            OverAllState state = result.get();

            List<TitleOption> titles = state.value(KEY_TITLES)
                    .map(value -> objectMapper.convertValue(value, new TypeReference<List<TitleOption>>() {
                    }))
                    .orElseThrow(() -> new IllegalStateException("缺少状态：" + KEY_TITLES));

            articleState.setTitleOptions(titles);

            log.info("阶段1：标题生成完成, count={}", titles.size());
        } catch (GraphStateException e) {
            throw new IllegalStateException("阶段1图构建失败", e);
        }
    }

    /**
     * 阶段1：流式生成标题方案。
     */
    public void executePhase1GenerateTitles(ArticleState articleState, Consumer<String> streamHandler) {
        log.info("阶段1：开始流式生成标题, taskId={}", articleState.getTaskId());

        List<TitleOption> titles = titleGeneratorAgent.generateTitles(
                articleState.getTopic(),
                articleState.getStyle(),
                streamHandler
        );

        articleState.setTitleOptions(titles);
        log.info("阶段1：流式标题生成完成, count={}", titles.size());
    }

    /**
     * 阶段2：根据标题方案生成大纲。
     */
    public void executePhase2GenerateOutline(ArticleState articleState) {
        log.info("阶段2：开始生成大纲, taskId={}", articleState.getTaskId());

        try {
            StateGraph graph = buildPhase2Graph();
            CompiledGraph compiledGraph = graph.compile();

            Map<String, Object> inputs = new HashMap<>();
            inputs.put(KEY_TOPIC, articleState.getTopic());
            inputs.put(KEY_STYLE, articleState.getStyle());
            inputs.put(KEY_TITLES, articleState.getTitleOptions());
            // 大纲 Agent 可以知道用户选了哪个标题
            inputs.put(KEY_SELECTED_TITLE, articleState.getSelectedTitle());

            Optional<OverAllState> result = compiledGraph.invoke(inputs);
            if (result.isEmpty()) {
                throw new IllegalStateException("大纲生成失败：没有返回结果");
            }

            OverAllState state = result.get();

            ArticleOutline outline = state.value(KEY_OUTLINE)
                    .map(this::toArticleOutline)
                    .orElseThrow(() -> new IllegalStateException("缺少状态：" + KEY_OUTLINE));

            articleState.setOutline(outline);

            log.info("阶段2：大纲生成完成, sections={}", outline.sections().size());
        } catch (GraphStateException e) {
            throw new IllegalStateException("阶段2图构建失败", e);
        }
    }

    /**
     * 阶段2：流式生成大纲。
     */
    public void executePhase2GenerateOutline(ArticleState articleState, Consumer<String> streamHandler) {
        log.info("阶段2：开始流式生成大纲, taskId={}", articleState.getTaskId());

        ArticleOutline outline = outlineGeneratorAgent.generateOutline(
                articleState.getTopic(),
                articleState.getStyle(),
                articleState.getSelectedTitle(),
                streamHandler
        );

        articleState.setOutline(outline);
        log.info("阶段2：流式大纲生成完成, sections={}", outline.sections().size());
    }

    /**
     * 阶段3：根据标题和大纲生成正文。
     */
    public void executePhase3GenerateContent(ArticleState articleState) {
        log.info("阶段3：开始生成正文, taskId={}", articleState.getTaskId());

        try {
            StateGraph graph = buildPhase3Graph();
            CompiledGraph compiledGraph = graph.compile();

            Map<String, Object> inputs = new HashMap<>();
            inputs.put(KEY_TOPIC, articleState.getTopic());
            inputs.put(KEY_STYLE, articleState.getStyle());
            inputs.put(KEY_SELECTED_TITLE, articleState.getSelectedTitle());
            inputs.put(KEY_OUTLINE, articleState.getOutline());

            Optional<OverAllState> result = compiledGraph.invoke(inputs);
            if (result.isEmpty()) {
                throw new IllegalStateException("正文生成失败：没有返回结果");
            }

            OverAllState state = result.get();

            String content = getRequiredText(state, KEY_CONTENT);
            articleState.setContent(content);

            log.info("阶段3：正文生成完成, length={}", content.length());
        } catch (GraphStateException e) {
            throw new IllegalStateException("阶段3图构建失败", e);
        }
    }

    /**
     * 阶段3：根据标题和大纲流式生成正文。
     */
    public void executePhase3GenerateContent(ArticleState articleState, Consumer<String> streamHandler) {
        log.info("阶段3：开始流式生成正文, taskId={}", articleState.getTaskId());

        String content = contentGeneratorAgent.generate(
                articleState.getTopic(),
                articleState.getStyle(),
                articleState.getSelectedTitle(),
                articleState.getOutline(),
                streamHandler
        );

        articleState.setContent(content);
        log.info("阶段3：流式正文生成完成, length={}", content.length());
    }

    /**
     * 阶段4：根据正文分析配图需求。
     */
    public void executePhase4AnalyzeImages(ArticleState articleState) {
        log.info("阶段4：开始分析配图需求, taskId={}", articleState.getTaskId());

        try {
            StateGraph graph = buildPhase4Graph();
            CompiledGraph compiledGraph = graph.compile();

            Map<String, Object> inputs = new HashMap<>();
            inputs.put(KEY_CONTENT, articleState.getContent());

            Optional<OverAllState> result = compiledGraph.invoke(inputs);
            if (result.isEmpty()) {
                throw new IllegalStateException("配图需求分析失败：没有返回结果");
            }

            OverAllState state = result.get();

            List<ImageRequirement> imageRequirements = state.value(KEY_IMAGE_REQUIREMENTS)
                    .map(value -> objectMapper.convertValue(value, new TypeReference<List<ImageRequirement>>() {
                    }))
                    .orElseThrow(() -> new IllegalStateException("缺少状态：" + KEY_IMAGE_REQUIREMENTS));

            articleState.setImageRequirements(imageRequirements);

            log.info("阶段4：配图需求分析完成, count={}", imageRequirements.size());
        } catch (GraphStateException e) {
            throw new IllegalStateException("阶段4图构建失败", e);
        }
    }

    /**
     * 阶段4：流式分析配图需求。
     */
    public void executePhase4AnalyzeImages(ArticleState articleState, Consumer<String> streamHandler) {
        log.info("阶段4：开始流式分析配图需求, taskId={}", articleState.getTaskId());

        List<ImageRequirement> imageRequirements = imageAnalyzerAgent.analyze(
                articleState.getContent(),
                streamHandler
        );

        articleState.setImageRequirements(imageRequirements);
        log.info("阶段4：流式配图需求分析完成, count={}", imageRequirements.size());
    }

    /**
     * 阶段5：根据配图需求搜索真实图片。
     */
    public void executePhase5GenerateImages(ArticleState articleState) {
        log.info("阶段5：开始生成图片, taskId={}", articleState.getTaskId());

        try {
            StateGraph graph = buildPhase5Graph();
            CompiledGraph compiledGraph = graph.compile();

            Map<String, Object> inputs = new HashMap<>();
            inputs.put(KEY_IMAGE_REQUIREMENTS, articleState.getImageRequirements());

            Optional<OverAllState> result = compiledGraph.invoke(inputs);
            if (result.isEmpty()) {
                throw new IllegalStateException("图片生成失败：没有返回结果");
            }

            OverAllState state = result.get();

            List<ImageResult> images = state.value(KEY_IMAGES)
                    .map(value -> objectMapper.convertValue(value, new TypeReference<List<ImageResult>>() {
                    }))
                    .orElseThrow(() -> new IllegalStateException("缺少状态：" + KEY_IMAGES));

            articleState.setImages(images);

            log.info("阶段5：图片生成完成, count={}", images.size());
        } catch (GraphStateException e) {
            throw new IllegalStateException("阶段5图构建失败", e);
        }
    }

    /**
     * 阶段6：合并图文内容。
     */
    public void executePhase6MergeContent(ArticleState articleState) {
        log.info("阶段6：开始合并图文, taskId={}", articleState.getTaskId());

        try {
            StateGraph graph = buildPhase6Graph();
            CompiledGraph compiledGraph = graph.compile();

            Map<String, Object> inputs = new HashMap<>();
            inputs.put(KEY_CONTENT, articleState.getContent());
            inputs.put(KEY_IMAGES, articleState.getImages());

            Optional<OverAllState> result = compiledGraph.invoke(inputs);
            if (result.isEmpty()) {
                throw new IllegalStateException("图文合并失败：没有返回结果");
            }

            OverAllState state = result.get();

            String fullContent = getRequiredText(state, KEY_FULL_CONTENT);
            articleState.setFullContent(fullContent);

            log.info("阶段6：图文合并完成, length={}", fullContent.length());
        } catch (GraphStateException e) {
            throw new IllegalStateException("阶段6图构建失败", e);
        }
    }

    /**
     * 阶段6：流式合并图文内容。
     */
    public void executePhase6MergeContent(ArticleState articleState, Consumer<String> streamHandler) {
        log.info("阶段6：开始流式合并图文, taskId={}", articleState.getTaskId());

        String fullContent = contentMergerAgent.merge(
                articleState.getContent(),
                articleState.getImages(),
                streamHandler
        );

        articleState.setFullContent(fullContent);
        log.info("阶段6：流式图文合并完成, length={}", fullContent.length());
    }

    /**
     * 构建阶段1图：标题生成。
     */
    private StateGraph buildPhase1Graph() throws GraphStateException {
        return new StateGraph(createKeyStrategyFactory())
                .addNode("title_generator", node_async(titleGeneratorAgent))
                .addEdge(START, "title_generator")
                .addEdge("title_generator", END);
    }

    /**
     * 构建阶段2图：大纲生成。
     */
    private StateGraph buildPhase2Graph() throws GraphStateException {
        return new StateGraph(createKeyStrategyFactory())
                .addNode("outline_generator", node_async(outlineGeneratorAgent))
                .addEdge(START, "outline_generator")
                .addEdge("outline_generator", END);
    }

    /**
     * 构建阶段3图：正文生成。
     */
    private StateGraph buildPhase3Graph() throws GraphStateException {
        return new StateGraph(createKeyStrategyFactory())
                .addNode("content_generator", node_async(contentGeneratorAgent))
                .addEdge(START, "content_generator")
                .addEdge("content_generator", END);
    }

    /**
     * 构建阶段4图：配图需求分析。
     */
    private StateGraph buildPhase4Graph() throws GraphStateException {
        return new StateGraph(createKeyStrategyFactory())
                .addNode("image_analyzer", node_async(imageAnalyzerAgent))
                .addEdge(START, "image_analyzer")
                .addEdge("image_analyzer", END);
    }

    /**
     * 构建阶段5图：Pexels 图片搜索。
     */
    private StateGraph buildPhase5Graph() throws GraphStateException {
        return new StateGraph(createKeyStrategyFactory())
                .addNode("pexels_image_generator", node_async(pexelsImageGenerator))
                .addEdge(START, "pexels_image_generator")
                .addEdge("pexels_image_generator", END);
    }

    /**
     * 构建阶段6图：图文合并。
     */
    private StateGraph buildPhase6Graph() throws GraphStateException {
        return new StateGraph(createKeyStrategyFactory())
                .addNode("content_merger", node_async(contentMergerAgent))
                .addEdge(START, "content_merger")
                .addEdge("content_merger", END);
    }

    /**
     * 从图状态中读取必填文本。
     */
    private String getRequiredText(OverAllState state, String key) {
        return state.value(key)
                .map(Object::toString)
                .filter(value -> !value.isBlank())
                .orElseThrow(() -> new IllegalStateException("缺少状态：" + key));
    }

    /**
     * 配置状态合并策略：同名 key 后写入覆盖前值。
     */
    private KeyStrategyFactory createKeyStrategyFactory() {
        return () -> {
            HashMap<String, KeyStrategy> strategies = new HashMap<>();
            strategies.put(KEY_TOPIC, new ReplaceStrategy());
            strategies.put(KEY_STYLE, new ReplaceStrategy());
            strategies.put(KEY_TITLES, new ReplaceStrategy());
            strategies.put(KEY_OUTLINE, new ReplaceStrategy());
            strategies.put(KEY_CONTENT, new ReplaceStrategy());
            // 大纲 Agent 可以知道用户选了哪个标题
            strategies.put(KEY_SELECTED_TITLE, new ReplaceStrategy());
            strategies.put(KEY_IMAGE_REQUIREMENTS, new ReplaceStrategy());
            strategies.put(KEY_IMAGES, new ReplaceStrategy());
            strategies.put(KEY_FULL_CONTENT, new ReplaceStrategy());

            return strategies;
        };
    }

    /**
     * 修正 StateGraph 传递后嵌套对象被转成 LinkedHashMap 的问题。
     */
    private ArticleOutline toArticleOutline(Object value) {
        if (value instanceof ArticleOutline outline) {
            List<OutlineSection> sections = objectMapper.convertValue(
                    outline.sections(),
                    new TypeReference<List<OutlineSection>>() {
                    }
            );

            return new ArticleOutline(
                    outline.selectedMainTitle(),
                    outline.selectedSubTitle(),
                    sections
            );
        }

        Map<String, Object> outlineMap = objectMapper.convertValue(
                value,
                new TypeReference<Map<String, Object>>() {
                }
        );

        List<OutlineSection> sections = objectMapper.convertValue(
                outlineMap.get("sections"),
                new TypeReference<List<OutlineSection>>() {
                }
        );

        return new ArticleOutline(
                String.valueOf(outlineMap.get("selectedMainTitle")),
                String.valueOf(outlineMap.get("selectedSubTitle")),
                sections
        );
    }


}
