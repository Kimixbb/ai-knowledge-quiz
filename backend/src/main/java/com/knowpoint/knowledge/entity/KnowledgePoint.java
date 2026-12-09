package com.knowpoint.knowledge.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("knowledge_point")
public class KnowledgePoint {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long subjectId;

    private Long parentId;

    private String name;

    private String description;

    private Integer level;

    /** AI / MANUAL */
    private String sourceType;

    private Integer examWeight;

    private Integer status;

    private LocalDateTime createdAt;
}
