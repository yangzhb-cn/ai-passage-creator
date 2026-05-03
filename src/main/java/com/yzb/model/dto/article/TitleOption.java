package com.yzb.model.dto.article;

/**
 * @author yangzhibin
 * @date 2026/5/3 00:23
 * @description 让标题 Agent 返回 List<TitleOption>，不是 Markdown 字符串
 */
public record TitleOption(
        String mainTitle,
        String subTitle,
        String reason
) {
}
