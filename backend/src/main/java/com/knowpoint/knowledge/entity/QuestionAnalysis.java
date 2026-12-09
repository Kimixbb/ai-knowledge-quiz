package com.knowpoint.knowledge.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("question_analysis")
public class QuestionAnalysis {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long questionId;

    private String correctExplanation;

    /** JSON 字符串：{"A":"...","B":"..."} */
    private String optionAnalysis;

    private String memoryTips;

    private String modelName;

    private Integer version;

    private LocalDateTime createdAt;
}
