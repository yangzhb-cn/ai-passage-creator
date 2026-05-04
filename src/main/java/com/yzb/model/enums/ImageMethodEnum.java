package com.yzb.model.enums;

import lombok.Getter;

/**
 * @author yangzhibin
 * @date 2026/5/4 04:50
 * @description 图片生成方式枚举。
 */
@Getter
public enum ImageMethodEnum {

    /**
     * Pexels 图库检索。
     */
    PEXELS("PEXELS", "Pexels 图库", false),

    /**
     * Picsum 随机图，作为降级方案。
     */
    PICSUM("PICSUM", "Picsum 随机图", false);

    private final String value;

    private final String description;

    /**
     * 是否为 AI 生图方式。
     */
    private final boolean aiGenerated;

    ImageMethodEnum(String value, String description, boolean aiGenerated) {
        this.value = value;
        this.description = description;
        this.aiGenerated = aiGenerated;
    }

    /**
     * 根据 value 获取枚举。
     */
    public static ImageMethodEnum getByValue(String value) {
        if (value == null) {
            return null;
        }

        for (ImageMethodEnum methodEnum : values()) {
            if (methodEnum.getValue().equals(value)) {
                return methodEnum;
            }
        }

        return null;
    }

    /**
     * 默认图片来源。
     */
    public static ImageMethodEnum getDefaultMethod() {
        return PEXELS;
    }

    /**
     * 降级图片来源。
     */
    public static ImageMethodEnum getFallbackMethod() {
        return PICSUM;
    }
}
