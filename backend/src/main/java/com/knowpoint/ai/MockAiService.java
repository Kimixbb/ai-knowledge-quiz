package com.knowpoint.ai;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 本地规则版 AI：没有配置 DeepSeek API Key 时兜底使用。
 * 保证「AI 不可用也不影响刷题主流程」，同时让课程演示可以离线跑通。
 */
@Component
public class MockAiService implements AiService {

    @Override
    public ClassifyResult classify(ClassifyInput input) {
        if (input.candidates() == null || input.candidates().isEmpty()) {
            return new ClassifyResult("综合知识", List.of(), 0.5, "暂无可用知识点，创建通用分类");
        }
        String text = input.content() + " " + input.options().stream()
                .map(o -> o.key() + o.content()).reduce("", String::concat);

        AiService.Kp best = null;
        double bestScore = -1;
        for (AiService.Kp kp : input.candidates()) {
            String name = kp.name();
            double score = 0;
            if (name.length() >= 2 && text.contains(name)) {
                score += 3;
            }
            int hit = 0;
            for (char c : name.toCharArray()) {
                if (text.indexOf(c) >= 0) {
                    hit++;
                }
            }
            score += (double) hit / Math.max(1, name.length());
            if (score > bestScore) {
                bestScore = score;
                best = kp;
            }
        }
        if (best == null) {
            best = input.candidates().get(0);
        }
        double confidence = Math.min(0.92, 0.55 + bestScore * 0.12);
        return new ClassifyResult(best.name(), List.of(), Math.round(confidence * 100) / 100.0,
                "关键词与「" + best.name() + "」匹配度最高（本地规则引擎）");
    }

    @Override
    public ExplainResult explain(ExplainInput input) {
        String answer = input.answer();
        String answerText = input.options().stream()
                .filter(o -> o.key().equalsIgnoreCase(answer))
                .map(AiService.Option::content)
                .findFirst().orElse("");

        Map<String, String> optionAnalysis = new LinkedHashMap<>();
        for (AiService.Option o : input.options()) {
            if (o.key().equalsIgnoreCase(answer)) {
                optionAnalysis.put(o.key(), "正确选项：与题干要求和法规规定一致。");
            } else {
                optionAnalysis.put(o.key(), "错误选项：与标准答案的表述不符，注意题干中的限定词（可以/不得、必须/应当）。");
            }
        }

        String explanation = "本题正确答案是 " + answer + "（" + answerText + "）。\n"
                + "判断要点：先圈出题干中的行为主体、道路类型和限定词，再对照法规原文逐项排除。";

        String tips = "记忆技巧：遇到「可以/允许」类表述先怀疑，法规类题目多以「不得/应当/必须」为正解；"
                + "涉及数字（限速、记分、罚款）的题目建议单独整理成对照表。";

        return new ExplainResult(explanation, optionAnalysis, tips);
    }

    @Override
    public String chat(QuestionContext ctx, List<Turn> history, String userMessage) {
        String msg = userMessage == null ? "" : userMessage;
        StringBuilder sb = new StringBuilder();
        sb.append("结合当前题目来看：\n");
        sb.append("题干：").append(ctx.content()).append("\n");
        sb.append("标准答案是 ").append(ctx.answer()).append("。\n\n");

        if (ctx.selectedAnswer() != null && !ctx.selectedAnswer().isBlank()
                && !ctx.selectedAnswer().equalsIgnoreCase(ctx.answer())) {
            sb.append("你选择的是 ").append(ctx.selectedAnswer())
                    .append("，这个选项与标准答案不一致。\n\n");
        }

        if (msg.contains("口诀") || msg.contains("记")) {
            sb.append("记忆口诀：\n");
            sb.append("· 标志题先看颜色和形状：红色多为禁令、黄色多为警告、蓝色多为指示；\n");
            sb.append("· 法规题抓关键词：不得、应当、必须、一律；\n");
            sb.append("· 数字题单独整理：高速公路最低 60、最高 120，能见度 200 米限速 60 等。\n");
        } else if (msg.contains("为什么") || msg.contains("错")) {
            sb.append("逐项分析：\n");
            for (Option o : ctx.options()) {
                sb.append("· ").append(o.key()).append(". ").append(o.content())
                        .append(o.key().equalsIgnoreCase(ctx.answer()) ? " —— 正确" : " —— 错误").append("\n");
            }
            sb.append("\n判断依据：法规类题目以条文原意为准，注意选项是否把「可以」换成了「必须」、把「应当」换成了「不得」。\n");
        } else if (msg.contains("知识点") || msg.contains("考什么")) {
            sb.append("本题关联知识点：").append(String.join("、", ctx.knowledgePoints())).append("。\n");
            sb.append("建议先掌握该知识点的定义，再回看错题，效果比单纯背答案好。\n");
        } else {
            sb.append("解题思路：\n");
            sb.append("1. 找主体：谁在什么道路上做什么；\n");
            sb.append("2. 找限定：可以/不得、必须/应当、速度/距离/记分等数字；\n");
            sb.append("3. 排干扰：与题干主体或道路类型不符的选项直接排除。\n\n");
            sb.append("如果你愿意，可以继续问「为什么不是 B」「有口诀吗」「这个知识点怎么考」。\n");
        }
        sb.append("\n（提示：当前为本地规则引擎回答，配置 DEEPSEEK_API_KEY 后可获得更细致的讲解。）");
        return sb.toString();
    }

    @Override
    public String similar(ExplainInput input) {
        List<AiService.Option> opts = new ArrayList<>(input.options());
        StringBuilder sb = new StringBuilder();
        sb.append("{\"content\":\"关于本题考点，下列说法正确的是？\",\"options\":[");
        for (int i = 0; i < opts.size(); i++) {
            if (i > 0) {
                sb.append(",");
            }
            sb.append("{\"key\":\"").append(opts.get(i).key()).append("\",\"content\":\"")
                    .append(opts.get(i).content().replace("\"", "\\\"")).append("\"}");
        }
        sb.append("],\"answer\":\"").append(input.answer()).append("\",\"note\":\"本地规则生成的变式题，需人工校验\"}");
        return sb.toString();
    }
}
