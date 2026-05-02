package com.yzb.agent.agents;

import com.alibaba.cloud.ai.graph.*;
import com.alibaba.cloud.ai.graph.exception.GraphStateException;
import com.alibaba.cloud.ai.graph.state.strategy.ReplaceStrategy;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static com.alibaba.cloud.ai.graph.StateGraph.END;
import static com.alibaba.cloud.ai.graph.StateGraph.START;
import static com.alibaba.cloud.ai.graph.action.AsyncNodeAction.node_async;

/**
 * @author yangzhibin
 * @date 2026/5/2 19:19
 * @description
 */

@Component
public class ArticleAgentOrchestrator {
    private static final String KEY_TOPIC = "topic";
    private static final String KEY_TITLES = "titles";
    private static final String KEY_OUTLINE = "outline";
    private static final String KEY_CONTENT = "content";

    private final TitleGeneratorAgent titleGeneratorAgent;
    private final OutlineGeneratorAgent outlineGeneratorAgent;
    private final ContentGeneratorAgent contentGeneratorAgent;

    public ArticleAgentOrchestrator(TitleGeneratorAgent titleGeneratorAgent,
                                    OutlineGeneratorAgent outlineGeneratorAgent,
                                    ContentGeneratorAgent contentGeneratorAgent) {
        this.titleGeneratorAgent = titleGeneratorAgent;
        this.outlineGeneratorAgent = outlineGeneratorAgent;
        this.contentGeneratorAgent = contentGeneratorAgent;
    }

    public ArticleCreationResult createArticle(String topic) {
        try {
            StateGraph graph = buildGraph();
            CompiledGraph compiledGraph = graph.compile();

            Map<String, Object> inputs = new HashMap<>();
            inputs.put(KEY_TOPIC, topic);

            Optional<OverAllState> result = compiledGraph.invoke(inputs);
            if (result.isEmpty()) {
                throw new IllegalStateException("文章编排执行失败：没有返回结果");
            }

            OverAllState state = result.get();

            String titles = getRequiredText(state, KEY_TITLES);
            String outline = getRequiredText(state, KEY_OUTLINE);
            String content = getRequiredText(state, KEY_CONTENT);

            return new ArticleCreationResult(topic, titles, outline, content);
        } catch (GraphStateException e) {
            throw new IllegalStateException("文章编排图构建失败", e);
        }
    }

    private StateGraph buildGraph() throws GraphStateException {
        return new StateGraph(createKeyStrategyFactory())
                .addNode("title_generator", node_async(this::generateTitles))
                .addNode("outline_generator", node_async(this::generateOutline))
                .addNode("content_generator", node_async(this::generateContent))

                .addEdge(START, "title_generator")
                .addEdge("title_generator", "outline_generator")
                .addEdge("outline_generator", "content_generator")
                .addEdge("content_generator", END);
    }

    private Map<String, Object> generateTitles(OverAllState state) {
        String topic = getRequiredText(state, KEY_TOPIC);
        String titles = titleGeneratorAgent.generateTitles(topic);
        return Map.of(KEY_TITLES, titles);
    }

    private Map<String, Object> generateOutline(OverAllState state) {
        String topic = getRequiredText(state, KEY_TOPIC);
        String titles = getRequiredText(state, KEY_TITLES);

        String outline = outlineGeneratorAgent.generateOutline(topic, titles);
        return Map.of(KEY_OUTLINE, outline);
    }

    private Map<String, Object> generateContent(OverAllState state) {
        String topic = getRequiredText(state, KEY_TOPIC);
        String titles = getRequiredText(state, KEY_TITLES);
        String outline = getRequiredText(state, KEY_OUTLINE);

        String content = contentGeneratorAgent.generate(topic, titles, outline);
        return Map.of(KEY_CONTENT, content);
    }

    private String getRequiredText(OverAllState state, String key) {
        return state.value(key)
                .map(Object::toString)
                .filter(value -> !value.isBlank())
                .orElseThrow(() -> new IllegalStateException("缺少状态：" + key));
    }

    private KeyStrategyFactory createKeyStrategyFactory() {
        return () -> {
            HashMap<String, KeyStrategy> strategies = new HashMap<>();
            strategies.put(KEY_TOPIC, new ReplaceStrategy());
            strategies.put(KEY_TITLES, new ReplaceStrategy());
            strategies.put(KEY_OUTLINE, new ReplaceStrategy());
            strategies.put(KEY_CONTENT, new ReplaceStrategy());
            return strategies;
        };
    }

    public record ArticleCreationResult(
            String topic,
            String titles,
            String outline,
            String content
    ) {
    }
}
