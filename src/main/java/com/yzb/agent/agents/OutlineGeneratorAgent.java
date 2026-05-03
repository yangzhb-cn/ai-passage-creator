package com.yzb.agent.agents;

import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.action.NodeAction;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yzb.agent.config.StudioHookFactory;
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

    public OutlineGeneratorAgent(OpenAIChatModel deepSeekChatModel,
                                 StudioHookFactory studioHookFactory,
                                 ObjectMapper objectMapper) {
        this.deepSeekChatModel = deepSeekChatModel;
        this.studioHookFactory = studioHookFactory;
        this.objectMapper = objectMapper;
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
        ThrowUtils.throwIf(topic == null || topic.isBlank(), ErrorCode.PARAMS_ERROR, "topic 不能为空");
        ThrowUtils.throwIf(selectedTitle == null, ErrorCode.PARAMS_ERROR, "selectedTitle 不能为空");

        ReActAgent.Builder builder = ReActAgent.builder()
                .name("outline_generator")
                .sysPrompt("""
                        你是一个中文文章大纲策划助手。
                        请根据用户选题、文章风格和标题方案，生成一份结构化文章大纲。
                        
                        要求：
                        1. 必须围绕用户选中的标题生成大纲。
                        2. 生成 4 到 6 个章节。
                        3. 每个章节包含 2 到 3 个写作要点。
                        4. selectedMainTitle 使用用户选中的主标题。
                        5. selectedSubTitle 使用用户选中的副标题。
                        """)
                .model(deepSeekChatModel)
                .structuredOutputReminder(StructuredOutputReminder.PROMPT)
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
                        """.formatted(topic, style == null || style.isBlank() ? "默认" : style, selectedTitle))
                .build();

        Msg response = agent.call(userMessage, ArticleOutlineOutput.class).block(Duration.ofSeconds(90));

        ThrowUtils.throwIf(response == null, ErrorCode.OPERATION_ERROR, "大纲生成失败：模型没有返回内容");

        ArticleOutlineOutput output = response.getStructuredData(ArticleOutlineOutput.class);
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
}
