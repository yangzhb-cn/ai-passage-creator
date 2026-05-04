package com.yzb.model.enums;

/**
 * @author yangzhibin
 * @date 2026/5/3 23:55
 * @description 文章生成阶段枚举。
 */
public enum ArticlePhaseEnum {
    /**
     * 任务已创建。
     */
    CREATED,

    /**
     * 标题已生成。
     */
    TITLE_GENERATED,

    /**
     * 大纲已生成。
     */
    OUTLINE_GENERATED,

    /**
     * 正文已生成。
     */
    CONTENT_GENERATED,

    /**
     * 配图需求已分析。
     */
    IMAGE_ANALYZED,

    /**
     * 图片已生成。
     */
    IMAGE_GENERATED,

    /**
     * 图文已合并。
     */
    MERGED
}
