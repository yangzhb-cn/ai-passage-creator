package com.yzb.model.dto.article;

import com.yzb.model.enums.ArticlePhaseEnum;

import java.util.List;

/**
 * @author yangzhibin
 * @date 2026/5/4 02:10
 * @description /titles 只返回标题阶段需要的信息
 */
public record TitleGenerateResult(
        String taskId,
        String topic,
        String style,
        ArticlePhaseEnum phase,
        List<TitleOption> titleOptions
) {
}
