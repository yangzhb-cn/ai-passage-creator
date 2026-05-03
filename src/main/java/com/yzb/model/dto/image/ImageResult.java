package com.yzb.model.dto.image;

import java.util.List;

/**
 * @author yangzhibin
 * @date 2026/5/4 03:31
 * @description 配图结果。
 */
public record ImageResult(
        Integer position,
        String sectionTitle,
        String imageSource,
        String url,
        String description
) {
}
