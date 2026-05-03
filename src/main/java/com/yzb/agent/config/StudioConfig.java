package com.yzb.agent.config;

import io.agentscope.core.studio.StudioManager;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

/**
 * @author yangzhibin
 * @date 2026/5/2 23:36
 * @description
 */
@Slf4j
@Configuration
public class StudioConfig {

    public StudioConfig(
            @Value("${agentscope.studio.enabled}") boolean enabled,
            @Value("${agentscope.studio.url}") String studioUrl,
            @Value("${agentscope.studio.project}") String project
    ) {
        if (!enabled) {
            log.info("AgentScope Studio 未启用");
            return;
        }

        String runName = "run_" + System.currentTimeMillis();

        log.info("正在连接 AgentScope Studio, url={}, project={}, runName={}", studioUrl, project, runName);

        StudioManager.init()
                .studioUrl(studioUrl)
                .project(project)
                .runName(runName)
                .initialize()
                .block();

        log.info("AgentScope Studio 连接成功");
    }

    @PreDestroy
    public void shutdown() {
        if (StudioManager.isInitialized()) {
            StudioManager.shutdown();
            log.info("AgentScope Studio 已关闭");
        }
    }
}
