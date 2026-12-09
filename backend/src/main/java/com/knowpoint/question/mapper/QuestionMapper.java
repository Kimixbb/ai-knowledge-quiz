package com.knowpoint.question.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.knowpoint.question.entity.Question;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface QuestionMapper extends BaseMapper<Question> {
}