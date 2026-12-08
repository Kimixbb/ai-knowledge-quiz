package com.knowpoint.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowpoint.common.config.KnowpointProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * DeepSeek 官方 API 实现（OpenAI 兼容协议）。
 * 任何异常都会降级到本地规则引擎，保证主流程不中断。
 */
@Slf4j
public class DeepSeekAiService implements AiService {

    private final RestClient client;
    private final KnowpointProperties.Ai config;
    private final ObjectMapper mapper;
    private final MockAiService fallback = new MockAiService();

    public DeepSeekAiService(KnowpointProperties props, ObjectMapper mapper) {
        this.config = props.getAi();
        this.mapper = mapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(config.getTimeoutSeconds()));
        this.client = RestClient.builder()
                .baseUrl(config.getBaseUrl())
                .requestFactory(factory)
                .defaultHeader("Authorization", "Bearer " + config.getApiKey())
                .build();
    }

    @Override
    public ClassifyResult classify(ClassifyInput input) {
        try {
            StringBuilder kpList = new StringBuilder();
            for (Kp kp : input.candidates()) {
                kpList.append("- ").append(kp.name());
                if (kp.description() != null && !kp.description().isBlank()) {
                    kpList.append("：").append(kp.description());
                }
                kpList.append("\n");
            }
            StringBuilder options = new StringBuilder();
            for (Option o : input.options()) {
                options.append(o.key()).append(". ").append(o.content()).append("\n");
            }
            String system = """
                    你是一名考试题库的知识点标注专家。请从给定候选知识点中，为主问题选择最贴切的知识点。
                    只能输出 JSON，不要输出任何解释文字。JSON 结构：
                    {"primaryKp":"候选列表中的名称","secondaryKps":["名称"],"confidence":0.0-1.0,"reason":"一句话理由"}
                    若候选都不贴切，primaryKp 可给出一个更准确的新知识点名称（不超过 12 字）。
                    """;
            String user = "学科：" + input.subject()
                    + "\n题干：" + input.content()
                    + "\n选项：\n" + options
                    + "\n标准答案：" + input.answer()
                    + "\n候选知识点：\n" + kpList;

            String content = callJson(system, user);
            JsonNode node = mapper.readTree(content);
            String primary = node.path("primaryKp").asText("");
            List<String> secondary = new ArrayList<>();
            for (JsonNode s : node.path("secondaryKps")) {
                secondary.add(s.asText());
            }
            double confidence = node.path("confidence").asDouble(0.7);
            String reason = node.path("reason").asText("模型判定");
            if (primary.isBlank()) {
                throw new IllegalStateException("模型未返回知识点");
            }
            return new ClassifyResult(primary, secondary, confidence, reason);
        } catch (Exception e) {
            log.warn("DeepSeek 归类失败，降级本地规则：{}", e.getMessage());
            return fallback.classify(input);
        }
    }

    @Override
    public ExplainResult explain(ExplainInput input) {
        try {
            StringBuilder options = new StringBuilder();
            for (Option o : input.options()) {
                options.append(o.key()).append(". ").append(o.content()).append("\n");
            }
            String system = """
                    你是一名严谨的驾考题库讲解老师。只输出 JSON：
                    {"correctExplanation":"2-4 句，解释为什么正确","optionAnalysis":{"A":"...","B":"..."},"memoryTips":"口诀或易错提示"}
                    optionAnalysis 必须覆盖每一个选项，说明对或错的原因。
                    不得改变标准答案，不得编造法条条号；不确定的法规表述要写明「以题库标准答案为准」。
                    """;
            String user = "题干：" + input.content() + "\n选项：\n" + options + "\n标准答案：" + input.answer();
            String content = callJson(system, user);
            JsonNode node = mapper.readTree(content);

            Map<String, String> optionAnalysis = new LinkedHashMap<>();
            JsonNode oa = node.path("optionAnalysis");
            oa.fieldNames().forEachRemaining(k -> optionAnalysis.put(k, oa.path(k).asText()));

            return new ExplainResult(node.path("correctExplanation").asText(""),
                    optionAnalysis, node.path("memoryTips").asText(""));
        } catch (Exception e) {
            log.warn("DeepSeek 解析生成失败，降级本地规则：{}", e.getMessage());
            return fallback.explain(input);
        }
    }

    @Override
    public String chat(QuestionContext ctx, List<Turn> history, String userMessage) {
        try {
            String system = """
                    你是「驾轻」学习助手，正在围绕一道单选题答疑。
                    要求：先给思路再给结论；解释要贴合题干与选项；涉及法条时注明出处，不确定就说明不确定；
                    与题目无关的问题礼貌拒绝。回答使用中文，可分点，不要过长。
                    """;
            StringBuilder context = new StringBuilder();
            context.append("【当前题目】").append(ctx.content()).append("\n");
            for (Option o : ctx.options()) {
                context.append(o.key()).append(". ").append(o.content()).append("\n");
            }
            context.append("【标准答案】").append(ctx.answer()).append("\n");
            if (ctx.selectedAnswer() != null) {
                context.append("【用户选择】").append(ctx.selectedAnswer()).append("\n");
            }
            if (ctx.knowledgePoints() != null && !ctx.knowledgePoints().isEmpty()) {
                context.append("【关联知识点】").append(String.join("、", ctx.knowledgePoints())).append("\n");
            }

            List<Map<String, String>> messages = new ArrayList<>();
            messages.add(Map.of("role", "system", "content", system));
            messages.add(Map.of("role", "user", "content", context.toString()));
            for (Turn t : history) {
                messages.add(Map.of("role", t.role(), "content", t.content()));
            }
            messages.add(Map.of("role", "user", "content", userMessage));
            return call(messages, null);
        } catch (Exception e) {
            log.warn("DeepSeek 对话失败，降级本地规则：{}", e.getMessage());
            return fallback.chat(ctx, history, userMessage);
        }
    }

    @Override
    public String similar(ExplainInput input) {
        try {
            String system = """
                    你是题库出题老师。基于给定题目，生成一道同知识点的变式单选题，只输出 JSON：
                    {"content":"题干","options":[{"key":"A","content":"..."}],"answer":"A"}
                    要求：四个选项、只有一个正确答案、不要复制原题。
                    """;
            StringBuilder options = new StringBuilder();
            for (Option o : input.options()) {
                options.append(o.key()).append(". ").append(o.content()).append("\n");
            }
            String user = "原题：" + input.content() + "\n选项：\n" + options + "\n标准答案：" + input.answer();
            return callJson(system, user);
        } catch (Exception e) {
            log.warn("DeepSeek 变式题生成失败，降级本地规则：{}", e.getMessage());
            return fallback.similar(input);
        }
    }

    private String callJson(String system, String user) {
        return call(List.of(Map.of("role", "system", "content", system),
                Map.of("role", "user", "content", user)), "json_object");
    }

    private String call(List<Map<String, String>> messages, String responseFormat) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", config.getModel());
        body.put("messages", messages);
        body.put("temperature", 0.3);
        body.put("stream", false);
        if (responseFormat != null) {
            body.put("response_format", Map.of("type", responseFormat));
        }
        JsonNode resp = client.post()
                .uri("/chat/completions")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);
        if (resp == null || !resp.has("choices") || resp.path("choices").isEmpty()) {
            throw new IllegalStateException("模型返回为空");
        }
        String content = resp.path("choices").get(0).path("message").path("content").asText();
        return stripCodeFence(content);
    }

    private String stripCodeFence(String content) {
        String c = content.trim();
        if (c.startsWith("```")) {
            int first = c.indexOf('\n');
            int last = c.lastIndexOf("```");
            if (first > 0 && last > first) {
                c = c.substring(first + 1, last).trim();
            }
        }
        return c;
    }
}
