package com.yzb.model.dto.article;



import com.yzb.model.dto.image.ImageRequirement;
import com.yzb.model.dto.image.ImageResult;
import com.yzb.model.enums.ArticlePhaseEnum;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * @author yangzhibin
 * @date 2026/5/3 05:39
 * @description 文章生成状态：在多个 Agent 之间传递数据。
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
     * 当前生成阶段。
     */
    private ArticlePhaseEnum phase;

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

    /**
     * 配图需求列表。
     */
    private List<ImageRequirement> imageRequirements;

    /**
     * 配图结果列表。
     */
    private List<ImageResult> images;

    /**
     * 合并配图后的完整图文内容。
     */
    private String fullContent;
}
