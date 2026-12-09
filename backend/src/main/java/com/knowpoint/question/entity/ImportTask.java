package com.knowpoint.question.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("import_task")
public class ImportTask {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long bankId;

    private String fileName;

    private Integer totalCount;

    private Integer successCount;

    private Integer failCount;

    private Integer duplicateCount;

    private String status;

    private String errorMessage;

    private LocalDateTime createdAt;

    private LocalDateTime finishedAt;
}
