package com.yzb.model.dto.image;

import com.yzb.model.enums.ArticlePhaseEnum;

import java.util.List;

/**
 * @author yangzhibin
 * @date 2026/5/4 02:39
 * @description 配图需求分析结果。
 */
public record ImageAnalyzeResult(
        String taskId,
        ArticlePhaseEnum phase,
        List<ImageRequirement> imageRequirements
) {
}
