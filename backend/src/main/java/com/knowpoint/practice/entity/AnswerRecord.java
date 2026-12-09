package com.knowpoint.practice.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("answer_record")
public class AnswerRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long questionId;

    private String sessionId;

    private String selectedAnswer;

    private String standardAnswer;

    private Integer isCorrect;

    private Integer durationSeconds;

    private String practiceMode;

    private LocalDateTime answeredAt;
}
