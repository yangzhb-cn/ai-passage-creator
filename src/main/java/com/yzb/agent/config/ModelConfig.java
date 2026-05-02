package com.yzb.agent.config;

import io.agentscope.core.formatter.openai.OpenAIMultiAgentFormatter;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.OpenAIChatModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author yangzhibin
 * @date 2026/5/2 17:15
 * @description
 */
@Configuration
public class ModelConfig {

    @Value("${agentscope.deepseek.api-key}")
    private String apiKey;

    @Value("${agentscope.deepseek.base-url}")
    private String baseUrl;

    @Value("${agentscope.deepseek.model-name}")
    private String modelName;

    @Bean
    public OpenAIChatModel deepSeekChatModel() {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("请先在 .env 中配置 DEEPSEEK_API_KEY");
        }
        return OpenAIChatModel.builder()
                .apiKey(apiKey)
                .baseUrl(baseUrl)
                .modelName(modelName)
                // 多智能体
                //.formatter(new OpenAIMultiAgentFormatter())
                .build();
    }
}
