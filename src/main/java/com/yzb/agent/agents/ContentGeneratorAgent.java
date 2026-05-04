package com.yzb.agent.agents;

import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.action.NodeAction;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yzb.agent.config.StudioHookFactory;
import com.yzb.exception.ErrorCode;
import com.yzb.exception.ThrowUtils;
import com.yzb.model.dto.article.ArticleOutline;
import com.yzb.model.dto.article.TitleOption;
import io.agentscope.core.ReActAgent;
import io.agentscope.core.agent.Event;
import io.agentscope.core.agent.EventType;
import io.agentscope.core.agent.StreamOptions;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.model.OpenAIChatModel;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;
import java.util.function.Consumer;

/**
 * @author yangzhibin
 * @date 2026/5/2 17:13
 * @description 正文 Agent 读取 topic、style、titles、outline，输出 content
 */
@Component
public class ContentGeneratorAgent implements NodeAction {

    public static final String INPUT_TOPIC = "topic";
    public static final String INPUT_STYLE = "style";
    public static final String INPUT_SELECTED_TITLE = "selectedTitle";
    public static final String INPUT_OUTLINE = "outline";
    public static final String OUTPUT_CONTENT = "content";

    private final OpenAIChatModel deepSeekChatModel;
    private final StudioHookFactory studioHookFactory;
    private final ObjectMapper objectMapper;

    public ContentGeneratorAgent(OpenAIChatModel deepSeekChatModel,
                                 StudioHookFactory studioHookFactory,
                                 ObjectMapper objectMapper) {
        this.deepSeekChatModel = deepSeekChatModel;
        this.studioHookFactory = studioHookFactory;
        // StateGraph 传对象时可能变成 LinkedHashMap，用 objectMapper.convertValue 更稳
        this.objectMapper = objectMapper;
    }

    /**
     * StateGraph 节点入口：根据标题和大纲生成正文。
     */
    @Override
    public Map<String, Object> apply(OverAllState state) {
        String topic = state.value(INPUT_TOPIC)
                .map(Object::toString)
                .orElseThrow(() -> new IllegalArgumentException("缺少 topic 参数"));

        String style = state.value(INPUT_STYLE)
                .map(Object::toString)
                .orElse("");

        TitleOption selectedTitle = state.value(INPUT_SELECTED_TITLE)
                .map(value -> objectMapper.convertValue(value, TitleOption.class))
                .orElseThrow(() -> new IllegalArgumentException("缺少 selectedTitle 参数"));


        ArticleOutline outline = state.value(INPUT_OUTLINE)
                .map(value -> objectMapper.convertValue(value, ArticleOutline.class))
                .orElseThrow(() -> new IllegalArgumentException("缺少 outline 参数"));

        String content = generate(topic, style, selectedTitle, outline);
        return Map.of(OUTPUT_CONTENT, content);
    }

    /**
     * 调用模型，根据选题、风格、标题方案和大纲生成正文。
     */
    public String generate(String topic, String style, TitleOption selectedTitle, ArticleOutline outline) {
        return generate(topic, style, selectedTitle, outline, null);
    }

    /**
     * 调用模型，根据选题、风格、标题方案和大纲生成正文，并支持流式输出。
     */
    public String generate(String topic,
                           String style,
                           TitleOption selectedTitle,
                           ArticleOutline outline,
                           Consumer<String> streamHandler) {
        ThrowUtils.throwIf(topic == null || topic.isBlank(), ErrorCode.PARAMS_ERROR, "topic 不能为空");
        ThrowUtils.throwIf(selectedTitle == null, ErrorCode.PARAMS_ERROR, "selectedTitle 不能为空");
        ThrowUtils.throwIf(outline == null, ErrorCode.PARAMS_ERROR, "outline 不能为空");

        ReActAgent.Builder builder = ReActAgent.builder()
                .name("content_generator")
                .sysPrompt("""
                        你是一个中文文章创作助手。
                        请根据用户选题、文章风格、用户选中的标题和文章大纲，生成一篇结构清晰的 Markdown 文章。
                        要求：
                        1. 使用大纲中选定的主标题作为文章标题。
                        2. 开头有导语。
                        3. 正文分节清晰。
                        4. 结尾有总结。
                        5. 不要生成图片。
                        6. 不要编造数据来源。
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
                           选题：
                           %s
                        
                           文章风格：
                           %s
                        
                           用户选中的标题：
                           %s
                        
                           文章大纲：
                           %s
                        """.formatted(topic, style.isBlank() ? "默认" : style, selectedTitle, outline))

                .build();

        if (streamHandler != null) {
            return callAgentWithStream(agent, userMessage, streamHandler);
        }

        Msg response = agent.call(userMessage).block(Duration.ofSeconds(120));

        ThrowUtils.throwIf(response == null, ErrorCode.OPERATION_ERROR, "正文生成失败：模型没有返回内容");
        String content = response.getTextContent();
        ThrowUtils.throwIf(content == null || content.isBlank(), ErrorCode.OPERATION_ERROR, "正文生成失败：模型返回为空");

        return content;
    }

    /**
     * 使用 AgentScope stream API 流式生成正文。
     */
    private String callAgentWithStream(ReActAgent agent, Msg userMessage, Consumer<String> streamHandler) {
        StringBuilder contentBuilder = new StringBuilder();

        StreamOptions streamOptions = StreamOptions.builder()
                .eventTypes(EventType.REASONING, EventType.AGENT_RESULT)
                .incremental(true)
                .includeReasoningChunk(true)
                .includeReasoningResult(false)
                .includeActingChunk(false)
                .build();

        agent.stream(userMessage, streamOptions)
                .doOnNext(event -> handleStreamEvent(event, contentBuilder, streamHandler))
                .blockLast(Duration.ofSeconds(120));

        String content = contentBuilder.toString();
        ThrowUtils.throwIf(content.isBlank(), ErrorCode.OPERATION_ERROR, "正文生成失败：模型流式返回为空");

        return content;
    }

    /**
     * 处理 AgentScope 流式事件。
     */
    private void handleStreamEvent(Event event, StringBuilder contentBuilder, Consumer<String> streamHandler) {
        if (event == null || event.getMessage() == null) {
            return;
        }

        String chunk = event.getMessage().getTextContent();
        if (chunk == null || chunk.isBlank()) {
            return;
        }

        if (event.getType() == EventType.REASONING && !event.isLast()) {
            contentBuilder.append(chunk);
            streamHandler.accept(chunk);
            return;
        }

        // 如果模型或框架没有返回增量 chunk，使用最终结果兜底。
        if (event.getType() == EventType.AGENT_RESULT && contentBuilder.isEmpty()) {
            contentBuilder.append(chunk);
            streamHandler.accept(chunk);
        }
    }
}
