package com.yzb.agent.agents;

import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.action.NodeAction;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yzb.agent.config.StudioHookFactory;
import com.yzb.agent.support.AgentStreamResult;
import com.yzb.agent.support.AgentStreamRunner;
import com.yzb.model.dto.image.ImageResult;
import com.yzb.exception.ErrorCode;
import com.yzb.exception.ThrowUtils;
import io.agentscope.core.ReActAgent;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.model.OpenAIChatModel;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * @author yangzhibin
 * @date 2026/5/4 04:05
 * @description 图文合并 Agent：让 LLM 把图片自然插入正文。
 */
@Component
public class ContentMergerAgent implements NodeAction {

    public static final String INPUT_CONTENT = "content";
    public static final String INPUT_IMAGES = "images";
    public static final String OUTPUT_FULL_CONTENT = "fullContent";

    private final OpenAIChatModel deepSeekChatModel;
    private final StudioHookFactory studioHookFactory;
    private final ObjectMapper objectMapper;
    private final AgentStreamRunner agentStreamRunner;

    public ContentMergerAgent(OpenAIChatModel deepSeekChatModel,
                              StudioHookFactory studioHookFactory,
                              ObjectMapper objectMapper,
                              AgentStreamRunner agentStreamRunner) {
        this.deepSeekChatModel = deepSeekChatModel;
        this.studioHookFactory = studioHookFactory;
        this.objectMapper = objectMapper;
        this.agentStreamRunner = agentStreamRunner;
    }

    @Override
    public Map<String, Object> apply(OverAllState state) {
        String content = state.value(INPUT_CONTENT)
                .map(Object::toString)
                .orElseThrow(() -> new IllegalArgumentException("缺少 content 参数"));

        List<ImageResult> images = state.value(INPUT_IMAGES)
                .map(value -> objectMapper.convertValue(value, new TypeReference<List<ImageResult>>() {
                }))
                .orElseThrow(() -> new IllegalArgumentException("缺少 images 参数"));

        String fullContent = merge(content, images);
        return Map.of(OUTPUT_FULL_CONTENT, fullContent);
    }

    /**
     * 调用模型，把图片自然插入正文合适位置。
     */
    public String merge(String content, List<ImageResult> images) {
        return merge(content, images, null);
    }

    /**
     * 调用模型，流式把图片自然插入正文合适位置。
     */
    public String merge(String content, List<ImageResult> images, Consumer<String> streamHandler) {
        ThrowUtils.throwIf(content == null || content.isBlank(),
                ErrorCode.PARAMS_ERROR,
                "content 不能为空");
        ThrowUtils.throwIf(images == null || images.isEmpty(),
                ErrorCode.PARAMS_ERROR,
                "images 不能为空");

        String imagesJson;
        try {
            imagesJson = objectMapper.writeValueAsString(images);
        } catch (Exception e) {
            throw new IllegalStateException("图文合并失败：图片数据序列化失败", e);
        }

        ReActAgent.Builder builder = ReActAgent.builder()
                .name("content_merger")
                .sysPrompt("""
                        你是一个中文图文内容编辑助手。
                        请根据用户给出的 Markdown 正文和图片列表，重新输出一篇完整 Markdown 文章。
                        
                        要求：
                        1. 保留原文章的核心观点和结构，不要新增事实、数据来源或外部案例。
                        2. 把图片自然插入到最相关的章节附近，不要统一堆到文章最后。
                        3. 每张图片必须使用 Markdown 图片语法：![图片说明](图片URL)。
                        4. 每张图片最多使用一次，不能改写图片 URL。
                        5. 图片下方可以补一句简短说明。
                        6. 只输出最终 Markdown 正文，不要解释，不要代码块。
                        """)
                .model(deepSeekChatModel)
                .maxIters(1);

        var hook = studioHookFactory.createHook();
        if (hook != null) {
            builder.hook(hook);
        }

        ReActAgent agent = builder.build();

        Msg userMessage = Msg.builder()
                .name("user")
                .role(MsgRole.USER)
                .textContent("""
                        原始 Markdown 正文：
                        %s
                        
                        图片列表 JSON：
                        %s
                        """.formatted(content, imagesJson))
                .build();

        String fullContent;
        if (streamHandler == null) {
            Msg response = agent.call(userMessage).block(Duration.ofSeconds(120));

            ThrowUtils.throwIf(response == null, ErrorCode.OPERATION_ERROR, "图文合并失败：模型没有返回内容");

            fullContent = response.getTextContent();
        } else {
            AgentStreamResult result = agentStreamRunner.streamText(agent, userMessage, streamHandler);
            fullContent = result.content();
        }
        ThrowUtils.throwIf(fullContent == null || fullContent.isBlank(),
                ErrorCode.OPERATION_ERROR,
                "图文合并失败：模型返回为空");

        List<ImageResult> missingImages = findMissingImages(fullContent, images);
        if (!missingImages.isEmpty()) {
            fullContent = repairMissingImages(fullContent, missingImages);
        }

        List<ImageResult> stillMissingImages = findMissingImages(fullContent, images);
        ThrowUtils.throwIf(!stillMissingImages.isEmpty(),
                ErrorCode.OPERATION_ERROR,
                "图文合并失败：模型漏用了图片");

        return fullContent;

    }

    /**
     * 找出模型没有使用的图片。
     */
    private List<ImageResult> findMissingImages(String fullContent, List<ImageResult> images) {
        return images.stream()
                .filter(image -> image.url() == null
                        || image.url().isBlank()
                        || !fullContent.contains(image.url()))
                .toList();
    }

    /**
     * 让模型修复漏用图片的问题。
     */
    private String repairMissingImages(String fullContent, List<ImageResult> missingImages) {
        String missingImagesJson;
        try {
            missingImagesJson = objectMapper.writeValueAsString(missingImages);
        } catch (Exception e) {
            throw new IllegalStateException("图文合并修复失败：图片数据序列化失败", e);
        }

        ReActAgent.Builder builder = ReActAgent.builder()
                .name("content_merger_repair")
                .sysPrompt("""
                    你是一个中文图文内容编辑助手。
                    用户会给你一篇 Markdown 文章，以及漏用的图片列表。
                    
                    请在不改变原文核心内容的前提下，把漏用的图片自然插入到合适章节。
                    
                    要求：
                    1. 必须保留原文已有内容。
                    2. 必须使用所有漏用图片。
                    3. 图片必须使用 Markdown 图片语法：![图片说明](图片URL)。
                    4. 不能修改图片 URL。
                    5. 只输出修复后的完整 Markdown，不要解释，不要代码块。
                    """)
                .model(deepSeekChatModel)
                .maxIters(1);

        var hook = studioHookFactory.createHook();
        if (hook != null) {
            builder.hook(hook);
        }

        ReActAgent agent = builder.build();

        Msg userMessage = Msg.builder()
                .name("user")
                .role(MsgRole.USER)
                .textContent("""
                    当前 Markdown 文章：
                    %s
                    
                    漏用图片列表 JSON：
                    %s
                    """.formatted(fullContent, missingImagesJson))
                .build();

        Msg response = agent.call(userMessage).block(Duration.ofSeconds(120));

        ThrowUtils.throwIf(response == null,
                ErrorCode.OPERATION_ERROR,
                "图文合并修复失败：模型没有返回内容");

        String repairedContent = response.getTextContent();
        ThrowUtils.throwIf(repairedContent == null || repairedContent.isBlank(),
                ErrorCode.OPERATION_ERROR,
                "图文合并修复失败：模型返回为空");

        return repairedContent;
    }


}
