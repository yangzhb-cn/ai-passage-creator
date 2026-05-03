package com.yzb.service;

import com.yzb.agent.ArticleAgentOrchestrator;
import com.yzb.exception.ErrorCode;
import com.yzb.exception.ThrowUtils;
import com.yzb.model.dto.article.ArticleCreationResult;
import com.yzb.model.dto.article.ArticleState;
import com.yzb.model.dto.article.TitleOption;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * @author yangzhibin
 * @date 2026/5/2 17:13
 * @description
 */
@Service
public class ArticleAgentService {

    private final ArticleAgentOrchestrator articleAgentOrchestrator;
    // 没接 MySQL/Redis 前，先用内存保存每个任务的状态，taskId -> ArticleState
    private final Map<String, ArticleState> articleStateMap = new ConcurrentHashMap<>();

    public ArticleAgentService(ArticleAgentOrchestrator articleAgentOrchestrator) {
        this.articleAgentOrchestrator = articleAgentOrchestrator;
    }

    /**
     * 创建完整文章：标题、大纲、正文。/create 仍然能一次性跑完，只是默认选第一个标题
     */
    public ArticleCreationResult createArticle(String topic, String style) {
        ArticleState state = generateTitles(topic, style);

        state.setSelectedTitle(state.getTitleOptions().get(0));

        articleAgentOrchestrator.executePhase2GenerateOutline(state);
        articleAgentOrchestrator.executePhase3GenerateContent(state);

        return articleAgentOrchestrator.buildResult(state);
    }

    /**
     * 阶段1：生成标题方案。只跑阶段 1，不跑大纲和正文
     */
    public ArticleState generateTitles(String topic, String style) {
        ThrowUtils.throwIf(topic == null || topic.isBlank(), ErrorCode.PARAMS_ERROR, "topic 不能为空");

        ArticleState state = new ArticleState();
        state.setTaskId(String.valueOf(System.currentTimeMillis()));
        state.setTopic(topic);
        state.setStyle(style == null ? "" : style);

        articleAgentOrchestrator.executePhase1GenerateTitles(state);
        articleStateMap.put(state.getTaskId(), state);

        return state;
    }

    /**
     * 阶段2：选择标题后生成大纲。用户选一个标题，然后只生成大纲
     */
    public ArticleState generateOutline(String taskId, Integer titleIndex) {
        ThrowUtils.throwIf(taskId == null || taskId.isBlank(), ErrorCode.PARAMS_ERROR, "taskId 不能为空");
        ThrowUtils.throwIf(titleIndex == null, ErrorCode.PARAMS_ERROR, "titleIndex 不能为空");

        ArticleState state = articleStateMap.get(taskId);
        ThrowUtils.throwIf(state == null, ErrorCode.NOT_FOUND_ERROR, "任务不存在");

        ThrowUtils.throwIf(
                titleIndex < 0 || titleIndex >= state.getTitleOptions().size(),
                ErrorCode.PARAMS_ERROR,
                "titleIndex 不合法"
        );

        TitleOption selectedTitle = state.getTitleOptions().get(titleIndex);
        state.setSelectedTitle(selectedTitle);

        articleAgentOrchestrator.executePhase2GenerateOutline(state);
        articleStateMap.put(taskId, state);

        return state;
    }

    /**
     * 阶段3：根据已选标题和大纲生成正文。
     */
    public ArticleState generateContent(String taskId) {
        ThrowUtils.throwIf(taskId == null || taskId.isBlank(), ErrorCode.PARAMS_ERROR, "taskId 不能为空");

        ArticleState state = articleStateMap.get(taskId);
        ThrowUtils.throwIf(state == null, ErrorCode.PARAMS_ERROR, "任务不存在");
        ThrowUtils.throwIf(state.getSelectedTitle() == null, ErrorCode.PARAMS_ERROR, "请先选择标题");
        ThrowUtils.throwIf(state.getOutline() == null, ErrorCode.PARAMS_ERROR, "请先生成大纲");

        articleAgentOrchestrator.executePhase3GenerateContent(state);
        articleStateMap.put(taskId, state);

        return state;
    }


}