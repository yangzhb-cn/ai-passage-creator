package com.yzb.agent.agents;

import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.action.NodeAction;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yzb.agent.config.StudioHookFactory;
import com.yzb.agent.support.AgentStreamResult;
import com.yzb.agent.support.AgentStreamRunner;
import com.yzb.exception.ErrorCode;
import com.yzb.exception.ThrowUtils;
import com.yzb.model.dto.article.TitleOptionOutput;
import com.yzb.model.dto.article.TitleOption;
import com.yzb.model.dto.article.TitleOptionsOutput;
import io.agentscope.core.ReActAgent;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.model.OpenAIChatModel;
import io.agentscope.core.model.StructuredOutputReminder;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * @author yangzhibin
 * @date 2026/5/2 19:04
 * @description 让标题 Agent 自己成为 StateGraph 节点，从 state 里读 topic，输出 titles
 */
@Component
public class TitleGeneratorAgent implements NodeAction {

    public static final String INPUT_TOPIC = "topic";
    public static final String INPUT_STYLE = "style";
    public static final String OUTPUT_TITLES = "titles";

    private final OpenAIChatModel deepSeekChatModel;
    private final StudioHookFactory studioHookFactory;
    private final ObjectMapper objectMapper;
    private final AgentStreamRunner agentStreamRunner;

    public TitleGeneratorAgent(StudioHookFactory studioHookFactory,
                               OpenAIChatModel deepSeekChatModel,
                               ObjectMapper objectMapper,
                               AgentStreamRunner agentStreamRunner) {
        this.studioHookFactory = studioHookFactory;
        this.deepSeekChatModel = deepSeekChatModel;
        this.objectMapper = objectMapper;
        this.agentStreamRunner = agentStreamRunner;
    }

    /**
     * StateGraph 节点入口：生成标题方案。
     */
    @Override
    public Map<String, Object> apply(OverAllState state) {
        String topic = state.value(INPUT_TOPIC)
                .map(Object::toString)
                .orElseThrow(() -> new IllegalArgumentException("缺少 topic 参数"));

        String style = state.value(INPUT_STYLE)
                .map(Object::toString)
                .orElse("");

        List<TitleOption> titles = generateTitles(topic, style);
        return Map.of(OUTPUT_TITLES, titles);
    }

    /**
     * 调用模型，根据选题和风格生成标题方案。
     */
    public List<TitleOption> generateTitles(String topic, String style) {
        return generateTitles(topic, style, null);
    }

    /**
     * 调用模型，根据选题和风格流式生成标题方案。
     */
    public List<TitleOption> generateTitles(String topic, String style, Consumer<String> streamHandler) {
        ThrowUtils.throwIf(topic == null || topic.isBlank(), ErrorCode.PARAMS_ERROR, "topic 不能为空");

        ReActAgent.Builder builder = ReActAgent.builder()
                .name("title_generator")
                .sysPrompt("""
                        你是一个中文爆款文章标题策划助手。
                        根据用户给出的选题和文章风格，生成 5 个标题方案。
                        
                        输出要求：
                        1. 必须生成 5 个标题方案。
                        2. 每个标题方案包含 mainTitle、subTitle、reason。
                        3. mainTitle 是主标题。
                        4. subTitle 是副标题。
                        5. reason 是推荐理由。
                        6. 如果没有成功调用结构化输出工具，请返回包含 titles 字段的 JSON 对象。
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
                        选题：%s
                        文章风格：%s
                        """.formatted(topic, style == null || style.isBlank() ? "默认" : style))
                .build();

        TitleOptionsOutput output;
        if (streamHandler == null) {
            Msg response = agent.call(userMessage, TitleOptionsOutput.class).block(Duration.ofSeconds(90));
            ThrowUtils.throwIf(response == null, ErrorCode.OPERATION_ERROR, "标题生成失败：模型没有返回内容");
            output = getTitleOptionsOutput(response, null);
        } else {
            AgentStreamResult result = agentStreamRunner.streamText(agent, userMessage, streamHandler);
            output = getTitleOptionsOutput(result.finalMessage(), result.content());
        }

        ThrowUtils.throwIf(output == null || output.titles == null,
                ErrorCode.OPERATION_ERROR,
                "标题生成失败：结构化输出为空");

        List<TitleOption> titles = output.titles.stream()
                .map(title -> new TitleOption(
                        title.mainTitle,
                        title.subTitle,
                        title.reason
                ))
                .toList();
        validateTitleOptions(titles);
        return titles;
    }

    /**
     * 优先读取 AgentScope 结构化输出；没有 metadata 时回退解析文本 JSON。
     */
    private TitleOptionsOutput getTitleOptionsOutput(Msg response, String fallbackContent) {
        if (response != null && response.hasStructuredData()) {
            return response.getStructuredData(TitleOptionsOutput.class);
        }

        String content = fallbackContent;
        if ((content == null || content.isBlank()) && response != null) {
            content = response.getTextContent();
        }
        content = cleanJsonText(content);
        ThrowUtils.throwIf(content == null || content.isBlank(),
                ErrorCode.OPERATION_ERROR,
                "标题生成失败：模型返回为空");

        try {
            return objectMapper.readValue(content, TitleOptionsOutput.class);
        } catch (Exception ignored) {
            try {
                List<TitleOptionOutput> titles = objectMapper.readValue(
                        content,
                        new TypeReference<List<TitleOptionOutput>>() {
                        }
                );
                TitleOptionsOutput output = new TitleOptionsOutput();
                output.titles = titles;
                return output;
            } catch (Exception e) {
                throw new IllegalStateException("标题生成失败：模型没有返回可解析的结构化结果，原始内容：" + content, e);
            }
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

    /**
     * 校验标题生成结果是否完整。
     */
    private void validateTitleOptions(List<TitleOption> titles) {
        ThrowUtils.throwIf(titles == null || titles.size() != 5,
                ErrorCode.OPERATION_ERROR,
                "标题生成失败：必须生成 5 个标题");

        for (TitleOption title : titles) {
            ThrowUtils.throwIf(title.mainTitle() == null || title.mainTitle().isBlank(),
                    ErrorCode.OPERATION_ERROR,
                    "标题生成失败：mainTitle 不能为空");

            ThrowUtils.throwIf(title.subTitle() == null || title.subTitle().isBlank(),
                    ErrorCode.OPERATION_ERROR,
                    "标题生成失败：subTitle 不能为空");

            ThrowUtils.throwIf(title.reason() == null || title.reason().isBlank(),
                    ErrorCode.OPERATION_ERROR,
                    "标题生成失败：reason 不能为空");
        }
    }
}
