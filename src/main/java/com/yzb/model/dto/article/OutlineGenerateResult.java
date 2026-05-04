package com.yzb.model.dto.article;

import com.yzb.model.enums.ArticlePhaseEnum;

/**
 * @author yangzhibin
 * @date 2026/5/4 02:11
 * @description /outline 只返回选中的标题和大纲。
 */
public record OutlineGenerateResult(
        String taskId,
        String topic,
        String style,
        ArticlePhaseEnum phase,
        TitleOption selectedTitle,
        ArticleOutline outline
) {
}
