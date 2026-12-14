package com.knowpoint.practice.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("practice_session_question")
public class PracticeSessionQuestion {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String sessionId;

    private Long questionId;

    private Integer questionOrder;
}
