package com.yzb.model.dto.article;

import java.util.List;

/**
 * @author yangzhibin
 * @date 2026/5/2 19:58
 * @description 完整结果
 */public record ArticleCreationResult(
        String topic,
        String style,
        List<AgentStep> steps,
        List<TitleOption> titles,
        ArticleOutline outline,
        String content
) {
}
