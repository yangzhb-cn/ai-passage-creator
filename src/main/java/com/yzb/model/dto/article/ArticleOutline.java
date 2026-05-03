package com.yzb.model.dto.article;

import java.util.List;

/**
 * @author yangzhibin
 * @date 2026/5/3 00:40
 * @description
 */
public record ArticleOutline(
        String selectedMainTitle,
        String selectedSubTitle,
        List<OutlineSection> sections
) {
}
