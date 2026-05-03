package com.yzb.model.dto.article;

import java.util.Map;

/**
 * @author yangzhibin
 * @date 2026/5/2 19:57
 * @description 表示一个 Agent 的输入输出记录
 */public record AgentStep(String agentName,
                           Map<String, Object> input,
                           Map<String, Object> output) {
}
