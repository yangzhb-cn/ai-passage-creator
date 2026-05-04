package com.yzb.agent.support;

import io.agentscope.core.message.Msg;

/**
 * @author yangzhibin
 * @date 2026/5/4
 * @description AgentScope 流式调用结果。
 */
public record AgentStreamResult(String content, Msg finalMessage) {
}
