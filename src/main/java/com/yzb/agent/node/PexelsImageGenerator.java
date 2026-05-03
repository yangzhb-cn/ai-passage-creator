package com.yzb.agent.node;

import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.action.NodeAction;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yzb.dto.image.ImageRequirement;
import com.yzb.dto.image.ImageResult;
import com.yzb.service.image.PexelsService;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * @author yangzhibin
 * @date 2026/5/4 03:33
 * @description Pexels 图片生成节点：根据配图需求搜索真实图片。
 */
@Component
public class PexelsImageGenerator implements NodeAction {

    public static final String INPUT_IMAGE_REQUIREMENTS = "imageRequirements";
    public static final String OUTPUT_IMAGES = "images";

    private final PexelsService pexelsService;
    private final ObjectMapper objectMapper;

    public PexelsImageGenerator(PexelsService pexelsService, ObjectMapper objectMapper) {
        this.pexelsService = pexelsService;
        this.objectMapper = objectMapper;
    }

    @Override
    public Map<String, Object> apply(OverAllState state) {
        List<ImageRequirement> requirements = state.value(INPUT_IMAGE_REQUIREMENTS)
                .map(value -> objectMapper.convertValue(value, new TypeReference<List<ImageRequirement>>() {
                }))
                .orElseThrow(() -> new IllegalArgumentException("缺少 imageRequirements 参数"));

        List<ImageResult> images = requirements.stream()
                .map(requirement -> {
                    String url = pexelsService.searchImage(requirement.keywords());
                    if (url == null || url.isBlank()) {
                        url = "https://picsum.photos/1200/800?random=" + requirement.position();
                    }

                    return new ImageResult(
                            requirement.position(),
                            requirement.sectionTitle(),
                            url,
                            requirement.description()
                    );
                })
                .toList();

        return Map.of(OUTPUT_IMAGES, images);
    }
}
