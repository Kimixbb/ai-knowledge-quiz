package com.knowpoint.recommendation.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("recommendation_record")
public class RecommendationRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long questionId;

    private Long knowledgeId;

    private String reason;

    private BigDecimal priority;

    private String status;

    private String batchNo;

    private LocalDateTime createdAt;

    private LocalDateTime completedAt;
}
