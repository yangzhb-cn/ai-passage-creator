package com.yzb.service;

import com.yzb.agent.ArticleAgentOrchestrator;
import com.yzb.model.dto.article.*;
import com.yzb.model.dto.image.ImageAnalyzeResult;
import com.yzb.model.dto.image.ImageGenerateResult;
import com.yzb.model.dto.image.MergeContentResult;
import com.yzb.model.enums.ArticlePhaseEnum;
import com.yzb.exception.BusinessException;
import com.yzb.exception.ErrorCode;
import com.yzb.exception.ThrowUtils;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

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
     * 创建完整文章：开发阶段快速测试入口。
     */
    public ArticleCreationResult createArticle(String topic, String style) {
        ThrowUtils.throwIf(topic == null || topic.isBlank(), ErrorCode.PARAMS_ERROR, "topic 不能为空");

        ArticleState state = new ArticleState();
        state.setTaskId(String.valueOf(System.currentTimeMillis()));
        state.setTopic(topic);
        state.setStyle(style == null ? "" : style);
        state.setPhase(ArticlePhaseEnum.CREATED);

        TitleOption selectedTitle = new TitleOption(
                "AI 正在改变普通人的工作方式",
                "从重复劳动到效率升级，普通人也能用 AI 开始提效",
                "开发测试用固定标题，避免标题 Agent JSON 不稳定影响后续功能测试"
        );

        ArticleOutline outline = new ArticleOutline(
                selectedTitle.mainTitle(),
                selectedTitle.subTitle(),
                List.of(
                        new OutlineSection("AI 为什么开始影响普通人的工作", List.of("AI 工具门槛降低", "办公场景越来越多")),
                        new OutlineSection("普通人最容易用 AI 提效的场景", List.of("写文档", "做总结", "生成表格思路")),
                        new OutlineSection("AI 带来的工作方式变化", List.of("从手动执行变成人机协作", "从重复劳动转向判断和表达")),
                        new OutlineSection("普通人应该如何开始使用 AI", List.of("先从每天重复的任务开始", "不要追求工具数量，先形成习惯"))
                )
        );

        state.setTitleOptions(List.of(selectedTitle));
        state.setSelectedTitle(selectedTitle);
        state.setOutline(outline);
        state.setPhase(ArticlePhaseEnum.OUTLINE_GENERATED);

        articleAgentOrchestrator.executePhase3GenerateContent(state);
        state.setPhase(ArticlePhaseEnum.CONTENT_GENERATED);

        articleAgentOrchestrator.executePhase4AnalyzeImages(state);
        state.setPhase(ArticlePhaseEnum.IMAGE_ANALYZED);

        articleAgentOrchestrator.executePhase5GenerateImages(state);
        state.setPhase(ArticlePhaseEnum.IMAGE_GENERATED);

        articleAgentOrchestrator.executePhase6MergeContent(state);
        state.setPhase(ArticlePhaseEnum.MERGED);

        articleStateMap.put(state.getTaskId(), state);

        return articleAgentOrchestrator.buildResult(state);
    }

    /**
     * 创建完整文章，并通过 SSE 推送每个阶段的结果。
     */
    public ArticleState createArticleStream(String taskId,
                                            String topic,
                                            String style,
                                            Consumer<ArticleSseEvent> eventHandler,
                                            Consumer<String> titleStreamHandler,
                                            Consumer<String> outlineStreamHandler,
                                            Consumer<String> contentStreamHandler,
                                            Consumer<String> imageAnalyzeStreamHandler,
                                            Consumer<String> mergeStreamHandler) {
        ThrowUtils.throwIf(topic == null || topic.isBlank(), ErrorCode.PARAMS_ERROR, "topic 不能为空");

        ArticleState state = new ArticleState();
        state.setTaskId(taskId);
        state.setTopic(topic);
        state.setStyle(style == null ? "" : style);
        state.setPhase(ArticlePhaseEnum.CREATED);
        articleStateMap.put(state.getTaskId(), state);
        sendEvent(eventHandler, state, "任务已创建", Map.of("topic", state.getTopic(), "style", state.getStyle()));

        articleAgentOrchestrator.executePhase1GenerateTitles(state, titleStreamHandler);
        state.setPhase(ArticlePhaseEnum.TITLE_GENERATED);
        articleStateMap.put(state.getTaskId(), state);
        sendEvent(eventHandler, state, "标题已生成", buildTitleResult(state));

        ThrowUtils.throwIf(
                state.getTitleOptions() == null || state.getTitleOptions().isEmpty(),
                ErrorCode.OPERATION_ERROR,
                "标题生成失败"
        );
        state.setSelectedTitle(state.getTitleOptions().get(0));

        articleAgentOrchestrator.executePhase2GenerateOutline(state, outlineStreamHandler);
        state.setPhase(ArticlePhaseEnum.OUTLINE_GENERATED);
        articleStateMap.put(state.getTaskId(), state);
        sendEvent(eventHandler, state, "大纲已生成", buildOutlineResult(state));

        articleAgentOrchestrator.executePhase3GenerateContent(state, contentStreamHandler);
        state.setPhase(ArticlePhaseEnum.CONTENT_GENERATED);
        articleStateMap.put(state.getTaskId(), state);
        sendEvent(eventHandler, state, "正文已生成", buildContentResult(state));

        articleAgentOrchestrator.executePhase4AnalyzeImages(state, imageAnalyzeStreamHandler);
        state.setPhase(ArticlePhaseEnum.IMAGE_ANALYZED);
        articleStateMap.put(state.getTaskId(), state);
        sendEvent(eventHandler, state, "配图需求已分析", buildImageAnalyzeResult(state));

        articleAgentOrchestrator.executePhase5GenerateImages(state);
        state.setPhase(ArticlePhaseEnum.IMAGE_GENERATED);
        articleStateMap.put(state.getTaskId(), state);
        sendEvent(eventHandler, state, "真实配图已生成", buildImageGenerateResult(state));

        articleAgentOrchestrator.executePhase6MergeContent(state, mergeStreamHandler);
        state.setPhase(ArticlePhaseEnum.MERGED);
        articleStateMap.put(state.getTaskId(), state);
        sendEvent(eventHandler, state, "图文已合并", buildMergeContentResult(state));

        return state;
    }

    /**
     * 创建文章并纯文本流式输出正文。只执行到正文阶段，不做配图和图文合并。
     */
    public ArticleState createArticleTextStream(String topic,
                                                String style,
                                                Consumer<String> contentStreamHandler) {
        ThrowUtils.throwIf(topic == null || topic.isBlank(), ErrorCode.PARAMS_ERROR, "topic 不能为空");

        ArticleState state = new ArticleState();
        state.setTaskId(String.valueOf(System.currentTimeMillis()));
        state.setTopic(topic);
        state.setStyle(style == null ? "" : style);
        state.setPhase(ArticlePhaseEnum.CREATED);
        articleStateMap.put(state.getTaskId(), state);

        articleAgentOrchestrator.executePhase1GenerateTitles(state);
        state.setPhase(ArticlePhaseEnum.TITLE_GENERATED);
        articleStateMap.put(state.getTaskId(), state);

        ThrowUtils.throwIf(
                state.getTitleOptions() == null || state.getTitleOptions().isEmpty(),
                ErrorCode.OPERATION_ERROR,
                "标题生成失败"
        );
        state.setSelectedTitle(state.getTitleOptions().get(0));

        articleAgentOrchestrator.executePhase2GenerateOutline(state);
        state.setPhase(ArticlePhaseEnum.OUTLINE_GENERATED);
        articleStateMap.put(state.getTaskId(), state);

        articleAgentOrchestrator.executePhase3GenerateContent(state, contentStreamHandler);
        state.setPhase(ArticlePhaseEnum.CONTENT_GENERATED);
        articleStateMap.put(state.getTaskId(), state);

        return state;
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
        state.setPhase(ArticlePhaseEnum.CREATED);

        articleAgentOrchestrator.executePhase1GenerateTitles(state);
        state.setPhase(ArticlePhaseEnum.TITLE_GENERATED);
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
        checkPhaseIn(
                state,
                "当前任务不能生成大纲，请先生成标题，或在正文生成前重新选择标题",
                ArticlePhaseEnum.TITLE_GENERATED,
                ArticlePhaseEnum.OUTLINE_GENERATED
        );



        ThrowUtils.throwIf(
                titleIndex < 0 || titleIndex >= state.getTitleOptions().size(),
                ErrorCode.PARAMS_ERROR,
                "titleIndex 不合法"
        );

        TitleOption selectedTitle = state.getTitleOptions().get(titleIndex);
        state.setSelectedTitle(selectedTitle);
        // 用户换标题后，旧大纲和旧正文都不能再用了
        state.setOutline(null);
        state.setContent(null);

        articleAgentOrchestrator.executePhase2GenerateOutline(state);
        state.setPhase(ArticlePhaseEnum.OUTLINE_GENERATED);
        articleStateMap.put(taskId, state);

        return state;
    }

    /**
     * 阶段3：根据已选标题和大纲生成正文。
     */
    public ArticleState generateContent(String taskId) {
        ThrowUtils.throwIf(taskId == null || taskId.isBlank(), ErrorCode.PARAMS_ERROR, "taskId 不能为空");

        ArticleState state = articleStateMap.get(taskId);
        ThrowUtils.throwIf(state == null, ErrorCode.NOT_FOUND_ERROR, "任务不存在");

        checkPhase(state, ArticlePhaseEnum.OUTLINE_GENERATED, "当前任务不能生成正文，请先生成大纲");

        ThrowUtils.throwIf(state.getSelectedTitle() == null, ErrorCode.PARAMS_ERROR, "请先选择标题");
        ThrowUtils.throwIf(state.getOutline() == null, ErrorCode.PARAMS_ERROR, "请先生成大纲");

        articleAgentOrchestrator.executePhase3GenerateContent(state);
        state.setPhase(ArticlePhaseEnum.CONTENT_GENERATED);
        articleStateMap.put(taskId, state);

        return state;
    }

    /**
     * 阶段3：根据已选标题和大纲流式生成正文。
     */
    public ArticleState generateContentStream(String taskId, Consumer<String> streamHandler) {
        ThrowUtils.throwIf(taskId == null || taskId.isBlank(), ErrorCode.PARAMS_ERROR, "taskId 不能为空");

        ArticleState state = articleStateMap.get(taskId);
        ThrowUtils.throwIf(state == null, ErrorCode.NOT_FOUND_ERROR, "任务不存在");

        checkPhase(state, ArticlePhaseEnum.OUTLINE_GENERATED, "当前任务不能生成正文，请先生成大纲");

        ThrowUtils.throwIf(state.getSelectedTitle() == null, ErrorCode.PARAMS_ERROR, "请先选择标题");
        ThrowUtils.throwIf(state.getOutline() == null, ErrorCode.PARAMS_ERROR, "请先生成大纲");

        articleAgentOrchestrator.executePhase3GenerateContent(state, streamHandler);
        state.setPhase(ArticlePhaseEnum.CONTENT_GENERATED);
        articleStateMap.put(taskId, state);

        return state;
    }

    /**
     * 阶段4：分析配图需求。
     */
    public ArticleState analyzeImages(String taskId) {
        ThrowUtils.throwIf(taskId == null || taskId.isBlank(), ErrorCode.PARAMS_ERROR, "taskId 不能为空");

        ArticleState state = articleStateMap.get(taskId);
        ThrowUtils.throwIf(state == null, ErrorCode.NOT_FOUND_ERROR, "任务不存在");

        checkPhase(state, ArticlePhaseEnum.CONTENT_GENERATED, "当前任务不能分析配图，请先生成正文");

        articleAgentOrchestrator.executePhase4AnalyzeImages(state);
        state.setPhase(ArticlePhaseEnum.IMAGE_ANALYZED);
        articleStateMap.put(taskId, state);

        return state;
    }

    /**
     * 阶段5：生成真实配图。
     */
    public ArticleState generateImages(String taskId) {
        ThrowUtils.throwIf(taskId == null || taskId.isBlank(), ErrorCode.PARAMS_ERROR, "taskId 不能为空");

        ArticleState state = articleStateMap.get(taskId);
        ThrowUtils.throwIf(state == null, ErrorCode.NOT_FOUND_ERROR, "任务不存在");

        checkPhase(state, ArticlePhaseEnum.IMAGE_ANALYZED, "当前任务不能生成图片，请先分析配图需求");

        articleAgentOrchestrator.executePhase5GenerateImages(state);
        state.setPhase(ArticlePhaseEnum.IMAGE_GENERATED);
        articleStateMap.put(taskId, state);

        return state;
    }

    /**
     * 阶段6：合并图文内容。
     */
    public ArticleState mergeContent(String taskId) {
        ThrowUtils.throwIf(taskId == null || taskId.isBlank(), ErrorCode.PARAMS_ERROR, "taskId 不能为空");

        ArticleState state = articleStateMap.get(taskId);
        ThrowUtils.throwIf(state == null, ErrorCode.NOT_FOUND_ERROR, "任务不存在");

        checkPhase(state, ArticlePhaseEnum.IMAGE_GENERATED, "当前任务不能合并图文，请先生成图片");

        articleAgentOrchestrator.executePhase6MergeContent(state);
        state.setPhase(ArticlePhaseEnum.MERGED);
        articleStateMap.put(taskId, state);

        return state;
    }

    /**
     * 查询文章生成任务状态。
     */
    public ArticleState getArticleState(String taskId) {
        ThrowUtils.throwIf(taskId == null || taskId.isBlank(), ErrorCode.PARAMS_ERROR, "taskId 不能为空");

        ArticleState state = articleStateMap.get(taskId);
        ThrowUtils.throwIf(state == null, ErrorCode.NOT_FOUND_ERROR, "任务不存在");

        return state;
    }

    /**
     * 构造标题阶段返回结果。
     */
    public TitleGenerateResult buildTitleResult(ArticleState state) {
        return new TitleGenerateResult(
                state.getTaskId(),
                state.getTopic(),
                state.getStyle(),
                state.getPhase(),
                state.getTitleOptions()
        );
    }

    /**
     * 构造大纲阶段返回结果。
     */
    public OutlineGenerateResult buildOutlineResult(ArticleState state) {
        return new OutlineGenerateResult(
                state.getTaskId(),
                state.getTopic(),
                state.getStyle(),
                state.getPhase(),
                state.getSelectedTitle(),
                state.getOutline()
        );
    }

    /**
     * 构造正文阶段返回结果。
     */
    public ContentGenerateResult buildContentResult(ArticleState state) {
        return new ContentGenerateResult(
                state.getTaskId(),
                state.getTopic(),
                state.getStyle(),
                state.getPhase(),
                state.getSelectedTitle(),
                state.getOutline(),
                state.getContent()
        );
    }

    /**
     * 构造配图需求分析结果。
     */
    public ImageAnalyzeResult buildImageAnalyzeResult(ArticleState state) {
        return new ImageAnalyzeResult(
                state.getTaskId(),
                state.getPhase(),
                state.getImageRequirements()
        );
    }

    /**
     * 构造图片生成结果。
     */
    public ImageGenerateResult buildImageGenerateResult(ArticleState state) {
        return new ImageGenerateResult(
                state.getTaskId(),
                state.getPhase(),
                state.getImages()
        );
    }

    /**
     * 构造图文合并结果。
     */
    public MergeContentResult buildMergeContentResult(ArticleState state) {
        return new MergeContentResult(
                state.getTaskId(),
                state.getPhase(),
                state.getContent(),
                state.getImages(),
                state.getFullContent()
        );
    }

    /**
     * 校验任务当前阶段是否符合预期。
     */
    private void checkPhase(ArticleState state, ArticlePhaseEnum expectedPhase, String message) {
        ThrowUtils.throwIf(
                state.getPhase() != expectedPhase,
                ErrorCode.OPERATION_ERROR,
                message
        );
    }

    /**
     * 校验任务当前阶段是否在允许范围内。
     */
    private void checkPhaseIn(ArticleState state, String message, ArticlePhaseEnum... allowedPhases) {
        for (ArticlePhaseEnum allowedPhase : allowedPhases) {
            if (state.getPhase() == allowedPhase) {
                return;
            }
        }

        throw new BusinessException(ErrorCode.OPERATION_ERROR, message);
    }

    /**
     * 推送文章生成阶段事件。
     */
    private void sendEvent(Consumer<ArticleSseEvent> eventHandler,
                           ArticleState state,
                           String message,
                           Object data) {
        eventHandler.accept(new ArticleSseEvent(
                state.getTaskId(),
                state.getPhase(),
                message,
                data
        ));
    }


}
