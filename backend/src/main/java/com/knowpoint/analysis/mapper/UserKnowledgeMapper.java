package com.knowpoint.analysis.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.knowpoint.analysis.entity.UserKnowledge;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface UserKnowledgeMapper extends BaseMapper<UserKnowledge> {
}