package com.yzb.model.dto.article;

/**
 * @author yangzhibin
 * @date 2026/5/3 05:39
 * @description
 */

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 文章生成状态：在多个 Agent 之间传递数据。
 */
@Data
public class ArticleState implements Serializable {

    /**
     * 任务 ID，后面做异步任务、SSE、数据库时会用到。
     */
    private String taskId;

    /**
     * 用户输入的文章选题。
     */
    private String topic;

    /**
     * 文章风格。
     */
    private String style;

    /**
     * 标题 Agent 输出的标题方案。
     */
    private List<TitleOption> titleOptions;

    /**
     * 用户选中的标题。
     */
    private TitleOption selectedTitle;

    /**
     * 大纲 Agent 输出的大纲。
     */
    private ArticleOutline outline;

    /**
     * 正文 Agent 输出的文章内容。
     */
    private String content;
}
