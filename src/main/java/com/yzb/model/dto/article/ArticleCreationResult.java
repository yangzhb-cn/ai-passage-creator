package com.yzb.model.dto.article;

import com.yzb.model.dto.image.ImageRequirement;
import com.yzb.model.dto.image.ImageResult;
import com.yzb.model.enums.ArticlePhaseEnum;

import java.util.List;

/**
 * @author yangzhibin
 * @date 2026/5/2 19:58
 * @description 完整结果
 */public record ArticleCreationResult(
        String topic,
        String style,
        ArticlePhaseEnum phase,
        List<AgentStep> steps,
        List<TitleOption> titles,
        ArticleOutline outline,
        String content,
        List<ImageRequirement> imageRequirements,
        List<ImageResult> images,
        String fullContent
) {
}
