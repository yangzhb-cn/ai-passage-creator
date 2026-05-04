package com.yzb.agent.agents;

import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.action.NodeAction;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yzb.agent.config.StudioHookFactory;
import com.yzb.agent.support.AgentStreamResult;
import com.yzb.agent.support.AgentStreamRunner;
import com.yzb.exception.ErrorCode;
import com.yzb.exception.ThrowUtils;
import com.yzb.model.dto.article.ArticleOutline;
import com.yzb.model.dto.article.ArticleOutlineOutput;
import com.yzb.model.dto.article.OutlineSection;
import com.yzb.model.dto.article.TitleOption;
import io.agentscope.core.ReActAgent;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.model.OpenAIChatModel;
import io.agentscope.core.model.StructuredOutputReminder;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;
import java.util.function.Consumer;

/**
 * @author yangzhibin
 * @date 2026/5/2 19:08
 * @description 大纲 Agent 读取 topic、style、titles，输出 outline
 */
@Component
public class OutlineGeneratorAgent implements NodeAction {

    public static final String INPUT_TOPIC = "topic";
    public static final String INPUT_STYLE = "style";
    public static final String OUTPUT_OUTLINE = "outline";
    public static final String INPUT_SELECTED_TITLE = "selectedTitle";


    private final OpenAIChatModel deepSeekChatModel;
    private final StudioHookFactory studioHookFactory;
    private final ObjectMapper objectMapper;
    private final AgentStreamRunner agentStreamRunner;

    public OutlineGeneratorAgent(OpenAIChatModel deepSeekChatModel,
                                 StudioHookFactory studioHookFactory,
                                 ObjectMapper objectMapper,
                                 AgentStreamRunner agentStreamRunner) {
        this.deepSeekChatModel = deepSeekChatModel;
        this.studioHookFactory = studioHookFactory;
        this.objectMapper = objectMapper;
        this.agentStreamRunner = agentStreamRunner;
    }

    /**
     * StateGraph 节点入口：根据标题方案生成文章大纲。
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

        ArticleOutline outline = generateOutline(topic, style, selectedTitle);

        return Map.of(OUTPUT_OUTLINE, outline);
    }

    /**
     * 调用模型，根据选题、风格和标题方案生成结构化大纲。
     */
    public ArticleOutline generateOutline(String topic, String style, TitleOption selectedTitle) {
        return generateOutline(topic, style, selectedTitle, null);
    }

    /**
     * 调用模型，根据选题、风格和标题方案流式生成结构化大纲。
     */
    public ArticleOutline generateOutline(String topic,
                                          String style,
                                          TitleOption selectedTitle,
                                          Consumer<String> streamHandler) {
        ThrowUtils.throwIf(topic == null || topic.isBlank(), ErrorCode.PARAMS_ERROR, "topic 不能为空");
        ThrowUtils.throwIf(selectedTitle == null, ErrorCode.PARAMS_ERROR, "selectedTitle 不能为空");

        ReActAgent.Builder builder = ReActAgent.builder()
                .name("outline_generator")
                .sysPrompt("""
                        你是一个中文文章大纲策划助手。
                        请根据用户选题、文章风格和标题方案，生成一份结构化文章大纲。
                        
                        如果结构化输出工具没有生效，你也必须只返回 JSON 对象。
                        不要返回 Markdown。
                        不要解释。
                        不要使用代码块。
                        
                        JSON 格式如下：
                        {
                          "selectedMainTitle": "选中的主标题",
                          "selectedSubTitle": "选中的副标题",
                          "sections": [
                            {
                              "title": "章节标题",
                              "points": ["写作要点1", "写作要点2"]
                            }
                          ]
                        }
                        
                        要求：
                        1. 必须围绕用户选中的标题生成大纲。
                        2. 生成 4 到 6 个章节。
                        3. 每个章节包含 2 到 3 个写作要点。
                        4. selectedMainTitle 使用用户选中的主标题。
                        5. selectedSubTitle 使用用户选中的副标题。
                        6. 如果没有成功调用结构化输出工具，请返回包含 selectedMainTitle、selectedSubTitle、sections 字段的 JSON 对象。
                """)
                .model(deepSeekChatModel)
                .structuredOutputReminder(StructuredOutputReminder.TOOL_CHOICE)
                .maxIters(2);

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
                        """.formatted(topic, style == null || style.isBlank() ? "默认" : style, selectedTitle))
                .build();

        ArticleOutlineOutput output;
        if (streamHandler == null) {
            Msg response = agent.call(userMessage, ArticleOutlineOutput.class).block(Duration.ofSeconds(90));
            ThrowUtils.throwIf(response == null, ErrorCode.OPERATION_ERROR, "大纲生成失败：模型没有返回内容");
            output = getArticleOutlineOutput(response, null);
        } else {
            AgentStreamResult result = agentStreamRunner.streamText(agent, userMessage, streamHandler);
            output = getArticleOutlineOutput(result.finalMessage(), result.content());
        }

        ThrowUtils.throwIf(output == null,
                ErrorCode.OPERATION_ERROR,
                "大纲生成失败：结构化输出为空");

        return new ArticleOutline(
                output.selectedMainTitle,
                output.selectedSubTitle,
                output.sections == null ? null : output.sections.stream()
                        .map(section -> new OutlineSection(section.title, section.points))
                        .toList()
        );
    }

    /**
     * 优先读取 AgentScope 结构化输出；没有 metadata 时回退解析文本 JSON。
     */
    private ArticleOutlineOutput getArticleOutlineOutput(Msg response, String fallbackContent) {
        if (response != null && response.hasStructuredData()) {
            return response.getStructuredData(ArticleOutlineOutput.class);
        }

        String content = fallbackContent;
        if ((content == null || content.isBlank()) && response != null) {
            content = response.getTextContent();
        }
        content = cleanJsonText(content);
        ThrowUtils.throwIf(content == null || content.isBlank(),
                ErrorCode.OPERATION_ERROR,
                "大纲生成失败：模型返回为空");

        try {
            return objectMapper.readValue(content, ArticleOutlineOutput.class);
        } catch (Exception e) {
            throw new IllegalStateException("大纲生成失败：模型没有返回可解析的结构化结果，原始内容：" + content, e);
        }
    }

    /**
     * 去掉模型可能包裹的 Markdown 代码块。
     */
    private String cleanJsonText(String content) {
        if (content == null) {
            return null;
        }

        return content.trim()
                .replaceFirst("^```json\\s*", "")
                .replaceFirst("^```\\s*", "")
                .replaceFirst("\\s*```$", "")
                .trim();
    }
}
