package com.knowpoint.exam.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("exam_record")
public class ExamRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long bankId;

    private Integer totalCount;

    private Integer correctCount;

    private Integer score;

    private Integer passed;

    private Integer durationSeconds;

    private LocalDateTime startedAt;

    private LocalDateTime finishedAt;

    /** JSON：每题作答明细，便于复盘 */
    private String detail;
}
