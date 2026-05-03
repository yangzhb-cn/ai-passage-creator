package com.yzb.model.dto.image;

/**
 * @author yangzhibin
 * @date 2026/5/4 02:33
 * @description 让第 4 个 Agent 输出结构化配图需求
 */
public record ImageRequirement(
        Integer position,
        String sectionTitle,
        String imageType,
        String imageSource,
        String keywords,
        String description
) {
}
