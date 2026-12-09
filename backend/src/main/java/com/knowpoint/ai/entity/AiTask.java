package com.knowpoint.ai.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("ai_task")
public class AiTask {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String taskType;

    private Long relatedId;

    private String status;

    private String result;

    private String errorMessage;

    private LocalDateTime createdAt;

    private LocalDateTime finishedAt;
}
