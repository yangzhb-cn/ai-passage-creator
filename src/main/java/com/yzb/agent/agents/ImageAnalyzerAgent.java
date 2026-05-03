package com.yzb.agent.agents;

import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.action.NodeAction;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yzb.agent.config.StudioHookFactory;
import com.yzb.model.dto.image.ImageRequirement;
import com.yzb.enums.ImageMethodEnum;
import com.yzb.exception.ErrorCode;
import com.yzb.exception.ThrowUtils;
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

    public ImageAnalyzerAgent(OpenAIChatModel deepSeekChatModel,
                              StudioHookFactory studioHookFactory,
                              ObjectMapper objectMapper) {
        this.deepSeekChatModel = deepSeekChatModel;
        this.studioHookFactory = studioHookFactory;
        this.objectMapper = objectMapper;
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
                        
                        只输出 JSON 数组。
                        不要输出 Markdown。
                        不要输出解释。
                        不要输出代码块。
                        不要在 JSON 前后添加任何文字。
                        
                        数组包含 3 到 5 个对象。
                        每个对象必须包含且只能包含以下字段：
                        - position
                        - sectionTitle
                        - imageType
                        - imageSource
                        - keywords
                        - description
                        
                        JSON 格式必须严格如下：
                        [
                           {
                             "position": 1,
                             "sectionTitle": "章节标题",
                             "imageType": "illustration",
                             "imageSource": "PEXELS",
                             "keywords": "AI office productivity",
                             "description": "展示 AI 辅助办公的场景图"
                           }
                        ]
                        
                        要求：
                        1. position 从 1 开始递增。
                        2. sectionTitle 对应正文里的章节。
                        3. imageType 可选 illustration、diagram、screenshot、icon。
                        4. keywords 用英文关键词，方便后面接图库或生图。
                        5. imageSource 当前必须固定为 PEXELS。
                        6. 只返回 JSON，不要解释。
                        7. 不要返回 Markdown。
                        8. 不要使用 ```json 代码块。
                        9. 不要在 JSON 前后添加任何文字。
                        10. 所有字符串内容内部禁止使用英文双引号 "。
                        11. 如果需要强调词语，请使用《》或‘’。
                        12. JSON 必须能被 Jackson ObjectMapper 直接解析。
                        """)
                .model(deepSeekChatModel)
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

        Msg response = agent.call(userMessage).block(Duration.ofSeconds(90));
        ThrowUtils.throwIf(response == null, ErrorCode.OPERATION_ERROR, "配图需求分析失败：模型没有返回内容");

        String result = response.getTextContent();
        ThrowUtils.throwIf(result == null || result.isBlank(), ErrorCode.OPERATION_ERROR, "配图需求分析失败：模型返回为空");

        try {
            List<ImageRequirement> requirements = objectMapper.readValue(
                    result,
                    new TypeReference<List<ImageRequirement>>() {
                    }
            );
            validateImageRequirements(requirements);
            return requirements;
        } catch (Exception e) {
            throw new IllegalStateException("配图需求分析失败：模型返回的不是合法 JSON，原始内容：" + result, e);
        }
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
