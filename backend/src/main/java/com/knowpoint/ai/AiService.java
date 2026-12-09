package com.knowpoint.ai;

import java.util.List;
import java.util.Map;

public interface AiService {

    ClassifyResult classify(ClassifyInput input);

    ExplainResult explain(ExplainInput input);

    String chat(QuestionContext context, List<Turn> history, String userMessage);

    String similar(ExplainInput input);

    record Option(String key, String content) {
    }

    record Kp(String name, String description) {
    }

    record Turn(String role, String content) {
    }

    record ClassifyInput(String subject, String content, List<Option> options, String answer, List<Kp> candidates) {
    }

    record ClassifyResult(String primaryKp, List<String> secondaryKps, double confidence, String reason) {
    }

    record ExplainInput(String content, List<Option> options, String answer) {
    }

    record ExplainResult(String correctExplanation, Map<String, String> optionAnalysis, String memoryTips) {
    }

    record QuestionContext(String content, List<Option> options, String answer, String selectedAnswer,
                           List<String> knowledgePoints, String existingExplanation) {
    }
}
