package com.yzb.controller;

import com.yzb.common.BaseResponse;
import com.yzb.common.ResultUtils;
import com.yzb.model.dto.article.*;
import com.yzb.model.dto.image.ImageAnalyzeResult;
import com.yzb.model.dto.image.ImageGenerateResult;
import com.yzb.model.dto.image.MergeContentResult;
import com.yzb.exception.ErrorCode;
import com.yzb.exception.ThrowUtils;
import com.yzb.manager.SseEmitterManager;
import com.yzb.service.ArticleAgentService;
import com.yzb.service.image.PexelsService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/**
 * @author yangzhibin
 * @date 2026/5/2 17:13
 * @description
 */

@RestController
@RequestMapping("/api/articles")
public class ArticleController {

    private final ArticleAgentService articleAgentService;
    private final PexelsService pexelsService;
    private final SseEmitterManager sseEmitterManager;

    public ArticleController(ArticleAgentService articleAgentService,
                             PexelsService pexelsService,
                             SseEmitterManager sseEmitterManager) {
        this.articleAgentService = articleAgentService;
        this.pexelsService = pexelsService;
        this.sseEmitterManager = sseEmitterManager;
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
     * 流式创建完整文章。
     */
    @PostMapping("/create/stream")
    public SseEmitter createStream(
            @RequestBody(required = false) ArticleGenerateRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求体不能为空");

        String taskId = String.valueOf(System.currentTimeMillis());
        SseEmitter emitter = sseEmitterManager.createEmitter(taskId);

        new Thread(() -> {
            try {
                ArticleState state = articleAgentService.createArticleStream(
                        taskId,
                        request.topic(),
                        request.style(),
                        event -> sseEmitterManager.send(taskId, "phase", event),
                        chunk -> sseEmitterManager.send(taskId, "title_stream", chunk),
                        chunk -> sseEmitterManager.send(taskId, "outline_stream", chunk),
                        chunk -> sseEmitterManager.send(taskId, "content", chunk),
                        chunk -> sseEmitterManager.send(taskId, "image_analyze_stream", chunk),
                        chunk -> sseEmitterManager.send(taskId, "merge_stream", chunk)
                );
                sseEmitterManager.send(taskId, "complete", articleAgentService.buildMergeContentResult(state));
            } catch (Exception e) {
                sseEmitterManager.sendError(taskId, e);
            } finally {
                sseEmitterManager.complete(taskId);
            }
        }, "article-create-stream-" + taskId).start();

        return emitter;
    }

    /**
     * 纯文本流式创建文章正文。
     */
    @PostMapping(value = "/create/text-stream", produces = MediaType.TEXT_PLAIN_VALUE + ";charset=UTF-8")
    public StreamingResponseBody createTextStream(
            @RequestBody(required = false) ArticleGenerateRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求体不能为空");

        return outputStream -> articleAgentService.createArticleTextStream(
                request.topic(),
                request.style(),
                chunk -> {
                    try {
                        outputStream.write(chunk.getBytes(StandardCharsets.UTF_8));
                        outputStream.flush();
                    } catch (Exception e) {
                        throw new UncheckedIOException(new java.io.IOException(e));
                    }
                }
        );
    }

    /**
     * 生成标题
     */
    @PostMapping("/titles")
    public BaseResponse<TitleGenerateResult> generateTitles(
            @RequestBody(required = false) ArticleGenerateRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求体不能为空");

        ArticleState state = articleAgentService.generateTitles(request.topic(), request.style());
        return ResultUtils.success(articleAgentService.buildTitleResult(state));
    }


    /**
     * 选择标题并生成大纲
     */
    @PostMapping("/outline")
    public BaseResponse<OutlineGenerateResult> generateOutline(
            @RequestBody(required = false) ArticleTitleSelectRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求体不能为空");

        ArticleState state = articleAgentService.generateOutline(request.taskId(), request.titleIndex());
        return ResultUtils.success(articleAgentService.buildOutlineResult(state));
    }


    /**
     * 生成内容
     */
    @PostMapping("/content")
    public BaseResponse<ContentGenerateResult> generateContent(
            @RequestBody(required = false) ArticleTitleSelectRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求体不能为空");

        ArticleState state = articleAgentService.generateContent(request.taskId());
        return ResultUtils.success(articleAgentService.buildContentResult(state));
    }

    /**
     * 流式生成内容。
     */
    @PostMapping("/content/stream")
    public SseEmitter generateContentStream(
            @RequestBody(required = false) ArticleTitleSelectRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求体不能为空");

        String taskId = request.taskId();
        SseEmitter emitter = sseEmitterManager.createEmitter(taskId);

        new Thread(() -> {
            try {
                ArticleState state = articleAgentService.generateContentStream(
                        taskId,
                        chunk -> sseEmitterManager.send(taskId, "content", chunk)
                );
                sseEmitterManager.send(taskId, "complete", articleAgentService.buildContentResult(state));
            } catch (Exception e) {
                sseEmitterManager.sendError(taskId, e);
            } finally {
                sseEmitterManager.complete(taskId);
            }
        }, "content-stream-" + taskId).start();

        return emitter;
    }

    /**
     * 分析配图需求。
     */
    @PostMapping("/images/analyze")
    public BaseResponse<ImageAnalyzeResult> analyzeImages(
            @RequestBody(required = false) ArticleTitleSelectRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求体不能为空");

        ArticleState state = articleAgentService.analyzeImages(request.taskId());
        return ResultUtils.success(articleAgentService.buildImageAnalyzeResult(state));
    }

    /**
     * 生成真实配图。
     */
    @PostMapping("/images/generate")
    public BaseResponse<ImageGenerateResult> generateImages(
            @RequestBody(required = false) ArticleTitleSelectRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求体不能为空");

        ArticleState state = articleAgentService.generateImages(request.taskId());
        return ResultUtils.success(articleAgentService.buildImageGenerateResult(state));
    }

    /**
     * 合并图文内容。
     */
    @PostMapping("/content/merge")
    public BaseResponse<MergeContentResult> mergeContent(
            @RequestBody(required = false) ArticleTitleSelectRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求体不能为空");

        ArticleState state = articleAgentService.mergeContent(request.taskId());
        return ResultUtils.success(articleAgentService.buildMergeContentResult(state));
    }

    /**
     * 查询文章生成任务状态。
     */
    @GetMapping("/{taskId}")
    public BaseResponse<ArticleState> getArticleState(@PathVariable String taskId) {
        ArticleState result = articleAgentService.getArticleState(taskId);
        return ResultUtils.success(result);
    }

    /**
     * 测试 Pexels 图片搜索。
     */
    @GetMapping("/images/pexels/test")
    public BaseResponse<String> testPexels(@RequestParam String keywords) {
        String imageUrl = pexelsService.searchImage(keywords);
        return ResultUtils.success(imageUrl);
    }

}
