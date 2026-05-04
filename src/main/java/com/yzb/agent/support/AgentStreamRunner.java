package com.yzb.agent.support;

import com.yzb.exception.ErrorCode;
import com.yzb.exception.ThrowUtils;
import io.agentscope.core.ReActAgent;
import io.agentscope.core.agent.Event;
import io.agentscope.core.agent.EventType;
import io.agentscope.core.agent.StreamOptions;
import io.agentscope.core.message.Msg;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * @author yangzhibin
 * @date 2026/5/4
 * @description 统一封装 AgentScope 流式调用。
 */
@Component
public class AgentStreamRunner {

    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(120);

    /**
     * 调用 Agent 并流式输出文本片段。
     */
    public AgentStreamResult streamText(ReActAgent agent,
                                        Msg userMessage,
                                        Consumer<String> streamHandler) {
        return streamText(agent, userMessage, null, streamHandler);
    }

    /**
     * 调用 Agent 并流式输出文本片段，支持结构化输出类型。
     */
    public AgentStreamResult streamText(ReActAgent agent,
                                        Msg userMessage,
                                        Class<?> outputClass,
                                        Consumer<String> streamHandler) {
        StringBuilder contentBuilder = new StringBuilder();
        AtomicReference<Msg> finalMessageRef = new AtomicReference<>();

        StreamOptions streamOptions = StreamOptions.builder()
                .eventTypes(EventType.REASONING, EventType.AGENT_RESULT)
                .incremental(true)
                .includeReasoningChunk(true)
                .includeReasoningResult(false)
                .includeActingChunk(false)
                .build();

        if (outputClass == null) {
            agent.stream(userMessage, streamOptions)
                    .doOnNext(event -> handleEvent(event, contentBuilder, finalMessageRef, streamHandler))
                    .blockLast(DEFAULT_TIMEOUT);
        } else {
            agent.stream(userMessage, streamOptions, outputClass)
                    .doOnNext(event -> handleEvent(event, contentBuilder, finalMessageRef, streamHandler))
                    .blockLast(DEFAULT_TIMEOUT);
        }

        Msg finalMessage = finalMessageRef.get();
        String content = contentBuilder.toString();
        if (content.isBlank() && finalMessage != null && finalMessage.getTextContent() != null) {
            content = finalMessage.getTextContent();
        }

        ThrowUtils.throwIf(content.isBlank() && finalMessage == null,
                ErrorCode.OPERATION_ERROR,
                "Agent 流式调用失败：没有返回内容");

        return new AgentStreamResult(content, finalMessage);
    }

    /**
     * 处理 AgentScope 流式事件。
     */
    private void handleEvent(Event event,
                             StringBuilder contentBuilder,
                             AtomicReference<Msg> finalMessageRef,
                             Consumer<String> streamHandler) {
        if (event == null || event.getMessage() == null) {
            return;
        }

        if (event.getType() == EventType.AGENT_RESULT) {
            finalMessageRef.set(event.getMessage());
            appendFallbackContent(event, contentBuilder, streamHandler);
            return;
        }

        if (event.getType() != EventType.REASONING || event.isLast()) {
            return;
        }

        String chunk = event.getMessage().getTextContent();
        if (chunk == null || chunk.isBlank()) {
            return;
        }

        contentBuilder.append(chunk);
        if (streamHandler != null) {
            streamHandler.accept(chunk);
        }
    }

    /**
     * 如果框架没有产生增量 chunk，用最终结果补发一次。
     */
    private void appendFallbackContent(Event event,
                                       StringBuilder contentBuilder,
                                       Consumer<String> streamHandler) {
        if (!contentBuilder.isEmpty()) {
            return;
        }

        String content = event.getMessage().getTextContent();
        if (content == null || content.isBlank()) {
            return;
        }

        contentBuilder.append(content);
        if (streamHandler != null) {
            streamHandler.accept(content);
        }
    }
}
