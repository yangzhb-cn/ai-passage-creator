package com.yzb.model.dto.article;

/**
 * @author yangzhibin
 * @date 2026/5/3 21:50
 * @description 用户选择标题请求
 */
public record ArticleTitleSelectRequest(
        // titleIndex 从 0 开始，表示选择第几个标题
        String taskId,
        Integer titleIndex
) {
}
