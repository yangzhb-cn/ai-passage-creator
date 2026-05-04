package com.yzb.model.dto.image;

import com.yzb.model.enums.ArticlePhaseEnum;

import java.util.List;

/**
 * @author yangzhibin
 * @date 2026/5/4 03:44
 * @description 图片生成结果。
 */
public record ImageGenerateResult(
        String taskId,
        ArticlePhaseEnum phase,
        List<ImageResult> images
) {
}
