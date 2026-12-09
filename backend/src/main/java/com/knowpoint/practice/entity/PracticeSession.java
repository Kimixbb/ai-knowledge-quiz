package com.knowpoint.practice.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("practice_session")
public class PracticeSession {

    @TableId(type = IdType.INPUT)
    private String id;

    private Long userId;

    private String mode;

    private Long bankId;

    private Long knowledgeId;

    private Integer totalCount;

    private LocalDateTime createdAt;

    private LocalDateTime lastAccessAt;
}
