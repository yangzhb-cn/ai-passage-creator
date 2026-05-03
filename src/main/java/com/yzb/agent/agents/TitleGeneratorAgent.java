package com.yzb.agent.agents;

import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.action.NodeAction;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yzb.agent.config.StudioHookFactory;
import com.yzb.exception.ErrorCode;
import com.yzb.exception.ThrowUtils;
import com.yzb.model.dto.article.TitleOption;
import io.agentscope.core.ReActAgent;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.model.OpenAIChatModel;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Map;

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

    public TitleGeneratorAgent(StudioHookFactory studioHookFactory,
                               OpenAIChatModel deepSeekChatModel,
                               ObjectMapper objectMapper) {
        this.studioHookFactory = studioHookFactory;
        this.deepSeekChatModel = deepSeekChatModel;
        this.objectMapper = objectMapper;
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
        ThrowUtils.throwIf(topic == null || topic.isBlank(), ErrorCode.PARAMS_ERROR, "topic 不能为空");

        ReActAgent.Builder builder = ReActAgent.builder()
                .name("title_generator")
                .sysPrompt("""
                    你是一个中文爆款文章标题策划助手。
                    根据用户给出的选题和文章风格，生成 5 个标题方案。

                    只输出 JSON 数组，不要 Markdown，不要解释，不要代码块。
                    JSON 格式必须严格如下：
                    [
                      {
                        "mainTitle": "主标题",
                        "subTitle": "副标题",
                        "reason": "推荐理由"
                      }
                    ]
                    """)
                .model(deepSeekChatModel)
                .maxIters(3);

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

        Msg response = agent.call(userMessage).block(Duration.ofSeconds(90));

        ThrowUtils.throwIf(response == null, ErrorCode.OPERATION_ERROR, "标题生成失败：模型没有返回内容");

        String content = response.getTextContent();
        ThrowUtils.throwIf(content == null || content.isBlank(), ErrorCode.OPERATION_ERROR, "标题生成失败：模型返回为空");

        try {
            return objectMapper.readValue(content, new TypeReference<List<TitleOption>>() {});
        } catch (Exception e) {
            throw new IllegalStateException("标题生成失败：模型返回的不是合法 JSON，原始内容：" + content, e);
        }
    }
}
