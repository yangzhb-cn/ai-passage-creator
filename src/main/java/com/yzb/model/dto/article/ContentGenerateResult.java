package com.yzb.model.dto.article;

import com.yzb.model.enums.ArticlePhaseEnum;

/**
 * @author yangzhibin
 * @date 2026/5/4 02:13
 * @description /content 返回最终正文，但不暴露 titleOptions 全量历史。
 */
public record ContentGenerateResult(
        String taskId,
        String topic,
        String style,
        ArticlePhaseEnum phase,
        TitleOption selectedTitle,
        ArticleOutline outline,
        String content
) {
}
