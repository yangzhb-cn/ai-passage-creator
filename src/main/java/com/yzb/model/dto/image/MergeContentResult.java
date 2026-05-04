package com.yzb.model.dto.image;

import com.yzb.model.enums.ArticlePhaseEnum;

import java.util.List;

/**
 * @author yangzhibin
 * @date 2026/5/4 04:39
 * @description
 */
public record MergeContentResult(
        String taskId,
        ArticlePhaseEnum phase,
        String content,
        List<ImageResult> images,
        String fullContent
) {
}
