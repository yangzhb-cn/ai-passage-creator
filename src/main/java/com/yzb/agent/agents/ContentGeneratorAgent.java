package com.yzb.agent.agents;

import io.agentscope.core.ReActAgent;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.model.OpenAIChatModel;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;

/**
 * @author yangzhibin
 * @date 2026/5/2 17:13
 * @description
 */
@Component
public class ContentGeneratorAgent {
    private final OpenAIChatModel deepSeekChatModel;

    public ContentGeneratorAgent(OpenAIChatModel deepSeekChatModel) {
        this.deepSeekChatModel = deepSeekChatModel;
    }

    public String generate(String topic) {
        ReActAgent agent = ReActAgent.builder()
                .name("content_generator")
                .sysPrompt("""
                        你是一个中文文章创作助手。
                        请根据用户给出的选题，生成一篇结构清晰、适合阅读的 Markdown 文章。
                        文章需要包含标题、导语、正文小节和总结。
                        不要生成图片，不要编造数据来源。
                        """)
                .model(deepSeekChatModel)
                .maxIters(3)
                .build();

        Msg userMessage = Msg.builder()
                .name("user")
                .role(MsgRole.USER)
                .textContent("请根据这个选题写一篇文章：" + topic)
                .build();

        Msg response = agent.call(userMessage).block();

        if (response == null || response.getTextContent() == null || response.getTextContent().isBlank()) {
            throw new IllegalStateException("正文生成失败：模型没有返回内容");
        }

        return response.getTextContent();
    }
}
