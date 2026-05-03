package com.yzb.agent.node;

import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.action.NodeAction;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yzb.dto.image.ImageResult;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * @author yangzhibin
 * @date 2026/5/4 04:05
 * @description 图文合并 Agent：把图片 Markdown 追加到正文后面。
 */
@Component
public class ContentMergerAgent implements NodeAction {

    public static final String INPUT_CONTENT = "content";
    public static final String INPUT_IMAGES = "images";
    public static final String OUTPUT_FULL_CONTENT = "fullContent";

    private final ObjectMapper objectMapper;

    public ContentMergerAgent(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public Map<String, Object> apply(OverAllState state) {
        String content = state.value(INPUT_CONTENT)
                .map(Object::toString)
                .orElseThrow(() -> new IllegalArgumentException("缺少 content 参数"));

        List<ImageResult> images = state.value(INPUT_IMAGES)
                .map(value -> objectMapper.convertValue(value, new TypeReference<List<ImageResult>>() {
                }))
                .orElseThrow(() -> new IllegalArgumentException("缺少 images 参数"));

        StringBuilder builder = new StringBuilder(content);
        builder.append("\n\n---\n\n## 配图参考");

        images.stream()
                .sorted(Comparator.comparing(ImageResult::position))
                .forEach(image -> builder.append("\n\n")
                        .append("### ")
                        .append(image.sectionTitle())
                        .append("\n\n")
                        .append("![")
                        .append(image.sectionTitle())
                        .append("](")
                        .append(image.url())
                        .append(")")
                        .append("\n\n")
                        .append("> ")
                        .append(image.description()));

        return Map.of(OUTPUT_FULL_CONTENT, builder.toString());
    }
}
