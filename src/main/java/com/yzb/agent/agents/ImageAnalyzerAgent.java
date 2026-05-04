package com.yzb.agent.agents;

import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.action.NodeAction;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yzb.agent.config.StudioHookFactory;
import com.yzb.agent.support.AgentStreamResult;
import com.yzb.agent.support.AgentStreamRunner;
import com.yzb.model.dto.image.ImageRequirement;
import com.yzb.model.dto.image.ImageRequirementOutput;
import com.yzb.model.dto.image.ImageRequirementsOutput;
import com.yzb.model.enums.ImageMethodEnum;
import com.yzb.exception.ErrorCode;
import com.yzb.exception.ThrowUtils;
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
 * @date 2026/5/4 02:35
 * @description 配图需求分析 Agent：根据正文分析需要哪些图片。
 */
@Component
public class ImageAnalyzerAgent implements NodeAction {

    public static final String INPUT_CONTENT = "content";
    public static final String OUTPUT_IMAGE_REQUIREMENTS = "imageRequirements";

    private final OpenAIChatModel deepSeekChatModel;
    private final StudioHookFactory studioHookFactory;
    private final ObjectMapper objectMapper;
    private final AgentStreamRunner agentStreamRunner;

    public ImageAnalyzerAgent(OpenAIChatModel deepSeekChatModel,
                              StudioHookFactory studioHookFactory,
                              ObjectMapper objectMapper,
                              AgentStreamRunner agentStreamRunner) {
        this.deepSeekChatModel = deepSeekChatModel;
        this.studioHookFactory = studioHookFactory;
        this.objectMapper = objectMapper;
        this.agentStreamRunner = agentStreamRunner;
    }

    /**
     * StateGraph 节点入口：分析正文配图需求。
     */
    @Override
    public Map<String, Object> apply(OverAllState state) {
        String content = state.value(INPUT_CONTENT)
                .map(Object::toString)
                .orElseThrow(() -> new IllegalArgumentException("缺少 content 参数"));

        List<ImageRequirement> imageRequirements = analyze(content);
        return Map.of(OUTPUT_IMAGE_REQUIREMENTS, imageRequirements);
    }

    /**
     * 调用模型，根据正文生成配图需求。
     */
    public List<ImageRequirement> analyze(String content) {
        return analyze(content, null);
    }

    /**
     * 调用模型，根据正文流式生成配图需求。
     */
    public List<ImageRequirement> analyze(String content, Consumer<String> streamHandler) {
        ThrowUtils.throwIf(content == null || content.isBlank(),
                ErrorCode.PARAMS_ERROR,
                "content 不能为空");

        ReActAgent.Builder builder = ReActAgent.builder()
                .name("image_analyzer")
                .sysPrompt("""
                        你是一个文章配图策划助手。
                        请根据用户给出的文章正文，分析适合插入的配图需求。
                        
                        如果结构化输出工具没有生效，你也必须只返回 JSON 对象。
                        不要返回 Markdown。
                        不要解释。
                        不要使用代码块。
                        
                        JSON 格式如下：
                        {
                          "imageRequirements": [
                            {
                              "position": 1,
                              "sectionTitle": "章节标题",
                              "imageType": "illustration",
                              "imageSource": "PEXELS",
                              "keywords": "AI office productivity",
                              "description": "展示 AI 辅助办公的场景图"
                            }
                          ]
                        }
                        
                        要求：
                        1. position 从 1 开始递增。
                        2. sectionTitle 对应正文里的章节。
                        3. imageType 可选 illustration、diagram、screenshot、icon。
                        4. keywords 用英文关键词，方便后面接图库或生图。
                        5. imageSource 当前必须固定为 PEXELS。
                        6. 生成 3 到 5 个配图需求。
                        7. 如果没有成功调用结构化输出工具，请返回包含 imageRequirements 字段的 JSON 对象。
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
                        文章正文：
                        %s
                        """.formatted(content))
                .build();

        ImageRequirementsOutput output;
        if (streamHandler == null) {
            Msg response = agent.call(userMessage, ImageRequirementsOutput.class).block(Duration.ofSeconds(90));
            ThrowUtils.throwIf(response == null, ErrorCode.OPERATION_ERROR, "配图需求分析失败：模型没有返回内容");
            output = getImageRequirementsOutput(response, null);
        } else {
            AgentStreamResult result = agentStreamRunner.streamText(agent, userMessage, streamHandler);
            output = getImageRequirementsOutput(result.finalMessage(), result.content());
        }

        ThrowUtils.throwIf(output == null || output.imageRequirements == null,
                ErrorCode.OPERATION_ERROR,
                "配图需求分析失败：结构化输出为空");

        List<ImageRequirement> requirements = output.imageRequirements.stream()
                .map(requirement -> new ImageRequirement(
                        requirement.position,
                        requirement.sectionTitle,
                        requirement.imageType,
                        requirement.imageSource,
                        requirement.keywords,
                        requirement.description
                ))
                .toList();
        validateImageRequirements(requirements);
        return requirements;
    }

    /**
     * 优先读取 AgentScope 结构化输出；没有 metadata 时回退解析文本 JSON。
     */
    private ImageRequirementsOutput getImageRequirementsOutput(Msg response, String fallbackContent) {
        if (response != null && response.hasStructuredData()) {
            return response.getStructuredData(ImageRequirementsOutput.class);
        }

        String content = fallbackContent;
        if ((content == null || content.isBlank()) && response != null) {
            content = response.getTextContent();
        }
        content = cleanJsonText(content);
        ThrowUtils.throwIf(content == null || content.isBlank(),
                ErrorCode.OPERATION_ERROR,
                "配图需求分析失败：模型返回为空");

        try {
            return objectMapper.readValue(content, ImageRequirementsOutput.class);
        } catch (Exception ignored) {
            try {
                List<ImageRequirementOutput> imageRequirements = objectMapper.readValue(
                        content,
                        new TypeReference<List<ImageRequirementOutput>>() {
                        }
                );
                ImageRequirementsOutput output = new ImageRequirementsOutput();
                output.imageRequirements = imageRequirements;
                return output;
            } catch (Exception e) {
                throw new IllegalStateException("配图需求分析失败：模型没有返回可解析的结构化结果，原始内容：" + content, e);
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
     * 校验配图需求是否完整。
     */
    private void validateImageRequirements(List<ImageRequirement> requirements) {
        ThrowUtils.throwIf(requirements == null || requirements.isEmpty(),
                ErrorCode.OPERATION_ERROR,
                "配图需求分析失败：结果不能为空");

        for (ImageRequirement requirement : requirements) {
            ThrowUtils.throwIf(requirement.position() == null,
                    ErrorCode.OPERATION_ERROR,
                    "配图需求分析失败：position 不能为空");

            ThrowUtils.throwIf(requirement.sectionTitle() == null || requirement.sectionTitle().isBlank(),
                    ErrorCode.OPERATION_ERROR,
                    "配图需求分析失败：sectionTitle 不能为空");

            ThrowUtils.throwIf(requirement.imageType() == null || requirement.imageType().isBlank(),
                    ErrorCode.OPERATION_ERROR,
                    "配图需求分析失败：imageType 不能为空");

            ThrowUtils.throwIf(requirement.imageSource() == null || requirement.imageSource().isBlank(),
                    ErrorCode.OPERATION_ERROR,
                    "配图需求分析失败：imageSource 不能为空");

            ThrowUtils.throwIf(ImageMethodEnum.getByValue(requirement.imageSource()) == null,
                    ErrorCode.OPERATION_ERROR,
                    "配图需求分析失败：imageSource 不合法");

            ThrowUtils.throwIf(requirement.keywords() == null || requirement.keywords().isBlank(),
                    ErrorCode.OPERATION_ERROR,
                    "配图需求分析失败：keywords 不能为空");
        }
    }
}
