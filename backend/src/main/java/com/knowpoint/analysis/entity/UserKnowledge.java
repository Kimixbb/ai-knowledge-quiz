package com.knowpoint.analysis.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("user_knowledge")
public class UserKnowledge {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long knowledgeId;

    private Integer totalCount;

    private Integer correctCount;

    private BigDecimal masteryScore;

    /** WEAK / CONSOLIDATING / MASTERED */
    private String masteryStatus;

    private LocalDateTime lastPracticeAt;

    private LocalDateTime updatedAt;
}
