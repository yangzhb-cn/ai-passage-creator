package com.yzb.controller;

import com.yzb.agent.ArticleAgentOrchestrator;
import com.yzb.common.BaseResponse;
import com.yzb.common.ResultUtils;
import com.yzb.exception.ErrorCode;
import com.yzb.exception.ThrowUtils;
import com.yzb.model.dto.article.ArticleCreationResult;
import com.yzb.model.dto.article.ArticleGenerateRequest;
import com.yzb.model.dto.article.ArticleState;
import com.yzb.model.dto.article.ArticleTitleSelectRequest;
import com.yzb.service.ArticleAgentService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author yangzhibin
 * @date 2026/5/2 17:13
 * @description
 */

@RestController
@RequestMapping("/api/articles")
public class ArticleController {

    private final ArticleAgentService articleAgentService;

    public ArticleController(ArticleAgentService articleAgentService) {
        this.articleAgentService = articleAgentService;
    }

    @PostMapping("/create")
    public BaseResponse<ArticleCreationResult> create(
            @RequestBody(required = false) ArticleGenerateRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求体不能为空");

        ArticleCreationResult result =
                articleAgentService.createArticle(request.topic(), request.style());

        return ResultUtils.success(result);
    }
    /**
     * 生成标题
     */
    @PostMapping("/titles")
    public BaseResponse<ArticleState> generateTitles(
            @RequestBody(required = false) ArticleGenerateRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求体不能为空");

        ArticleState result = articleAgentService.generateTitles(request.topic(), request.style());
        return ResultUtils.success(result);
    }

    /**
     * 选择标题并生成大纲
     */
    @PostMapping("/outline")
    public BaseResponse<ArticleState> generateOutline(
            @RequestBody(required = false) ArticleTitleSelectRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求体不能为空");

        ArticleState result = articleAgentService.generateOutline(request.taskId(), request.titleIndex());
        return ResultUtils.success(result);
    }

    /**
     * 生成内容
     */
    @PostMapping("/content")
    public BaseResponse<ArticleState> generateContent(
            @RequestBody(required = false) ArticleTitleSelectRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求体不能为空");

        ArticleState result = articleAgentService.generateContent(request.taskId());
        return ResultUtils.success(result);
    }
}
