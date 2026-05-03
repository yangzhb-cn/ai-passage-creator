package com.yzb.agent.agents;

import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.action.NodeAction;
import com.yzb.agent.config.StudioHookFactory;
import com.yzb.model.dto.image.ImageRequirement;
import com.yzb.model.dto.image.ImageRequirementsOutput;
import com.yzb.enums.ImageMethodEnum;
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

    public ImageAnalyzerAgent(OpenAIChatModel deepSeekChatModel,
                              StudioHookFactory studioHookFactory) {
        this.deepSeekChatModel = deepSeekChatModel;
        this.studioHookFactory = studioHookFactory;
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
        ThrowUtils.throwIf(content == null || content.isBlank(),
                ErrorCode.PARAMS_ERROR,
                "content 不能为空");

        ReActAgent.Builder builder = ReActAgent.builder()
                .name("image_analyzer")
                .sysPrompt("""
                        你是一个文章配图策划助手。
                        请根据用户给出的文章正文，分析适合插入的配图需求。
                        
                        要求：
                        1. position 从 1 开始递增。
                        2. sectionTitle 对应正文里的章节。
                        3. imageType 可选 illustration、diagram、screenshot、icon。
                        4. keywords 用英文关键词，方便后面接图库或生图。
                        5. imageSource 当前必须固定为 PEXELS。
                        6. 生成 3 到 5 个配图需求。
                        """)
                .model(deepSeekChatModel)
                .structuredOutputReminder(StructuredOutputReminder.PROMPT)
                .maxIters(1);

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

        Msg response = agent.call(userMessage, ImageRequirementsOutput.class).block(Duration.ofSeconds(90));
        ThrowUtils.throwIf(response == null, ErrorCode.OPERATION_ERROR, "配图需求分析失败：模型没有返回内容");

        ImageRequirementsOutput output = response.getStructuredData(ImageRequirementsOutput.class);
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
