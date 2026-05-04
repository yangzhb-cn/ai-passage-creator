package com.yzb.model.dto.article;

import com.yzb.model.enums.ArticlePhaseEnum;

/**
 * @author yangzhibin
 * @date 2026/5/4
 * @description 文章生成 SSE 事件。
 */
public record ArticleSseEvent(
        String taskId,
        ArticlePhaseEnum phase,
        String message,
        Object data
) {
}
