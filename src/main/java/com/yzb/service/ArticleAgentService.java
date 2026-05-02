package com.yzb.service;

import com.yzb.agent.agents.ContentGeneratorAgent;
import org.springframework.stereotype.Service;

/**
 * @author yangzhibin
 * @date 2026/5/2 17:13
 * @description
 */
@Service
public class ArticleAgentService {

    private final ContentGeneratorAgent contentGeneratorAgent;

    public ArticleAgentService(ContentGeneratorAgent contentGeneratorAgent) {
        this.contentGeneratorAgent = contentGeneratorAgent;
    }

    public String generateArticle(String topic) {
        if (topic == null || topic.isBlank()) {
            throw new IllegalArgumentException("topic 不能为空");
        }

        return contentGeneratorAgent.generate(topic);
    }
}
