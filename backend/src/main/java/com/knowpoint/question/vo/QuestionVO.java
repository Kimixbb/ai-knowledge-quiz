package com.knowpoint.question.vo;

import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
@Builder
public class QuestionVO {

    private Long id;
    private Long bankId;
    private String content;
    private String questionType;
    private Integer difficulty;
    private List<OptionVO> options;
    private List<KpVO> knowledgePoints;
    /** 练习待作答状态下不返回 */
    private String standardAnswer;
    private AnalysisVO analysis;
    private Boolean favorite;

    public record OptionVO(String key, String content) {
    }

    public record KpVO(Long id, String name) {
    }

    public record AnalysisVO(String correctExplanation, Map<String, String> optionAnalysis, String memoryTips) {
    }
}
