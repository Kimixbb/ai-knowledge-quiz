package com.knowpoint.knowledge.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.knowpoint.bank.entity.QuestionBank;
import com.knowpoint.bank.mapper.QuestionBankMapper;
import com.knowpoint.common.exception.BizException;
import com.knowpoint.common.security.UserContext;
import com.knowpoint.knowledge.entity.KnowledgePoint;
import com.knowpoint.knowledge.entity.QuestionKnowledge;
import com.knowpoint.knowledge.mapper.KnowledgePointMapper;
import com.knowpoint.knowledge.mapper.QuestionKnowledgeMapper;
import com.knowpoint.question.entity.Question;
import com.knowpoint.question.mapper.QuestionMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:knowledge-assignment;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;NON_KEYWORDS=USER,VALUE,KEY,YEAR,DAY,MONTH",
        "knowpoint.ai.provider=mock"
})
class KnowledgeAssignmentIntegrationTest {

    @Autowired
    private KnowledgeService knowledgeService;
    @Autowired
    private QuestionBankMapper bankMapper;
    @Autowired
    private QuestionMapper questionMapper;
    @Autowired
    private KnowledgePointMapper kpMapper;
    @Autowired
    private QuestionKnowledgeMapper qkMapper;

    @AfterEach
    void clearContext() {
        UserContext.clear();
    }

    @Test
    void ownerCanAssignKnowledgeAndOtherUserCannot() {
        QuestionBank bank = new QuestionBank();
        bank.setName("人工校正测试题库");
        bank.setSubjectId(1L);
        bank.setOwnerId(1L);
        bank.setVisibility("PRIVATE");
        bank.setStatus(1);
        bank.setQuestionCount(1);
        bank.setCreatedAt(LocalDateTime.now());
        bank.setUpdatedAt(LocalDateTime.now());
        bank.setDeleted(0);
        bankMapper.insert(bank);

        Question question = new Question();
        question.setBankId(bank.getId());
        question.setContent("人工校正测试题");
        question.setQuestionType("SINGLE_CHOICE");
        question.setStandardAnswer("A");
        question.setDifficulty(3);
        question.setStatus(1);
        question.setDeleted(0);
        question.setCreatorId(1L);
        question.setCreatedAt(LocalDateTime.now());
        question.setUpdatedAt(LocalDateTime.now());
        questionMapper.insert(question);

        KnowledgePoint primary = kp("人工校正主知识点");
        KnowledgePoint secondary = kp("人工校正次知识点");

        UserContext.set(1L, "owner", "USER");
        KnowledgeService.ClassifyVO result = knowledgeService.assignKnowledge(question.getId(), primary.getId(),
                List.of(secondary.getId()), 1L);
        assertEquals(primary.getId(), result.primaryKpId());
        assertTrue(result.secondaryKps().contains(secondary.getName()));

        List<QuestionKnowledge> links = qkMapper.selectList(new LambdaQueryWrapper<QuestionKnowledge>()
                .eq(QuestionKnowledge::getQuestionId, question.getId()));
        assertEquals(2, links.size());
        assertEquals(1, links.stream().filter(link -> link.getIsPrimary() != null && link.getIsPrimary() == 1).count());

        UserContext.set(2L, "other", "USER");
        assertThrows(BizException.class, () -> knowledgeService.assignKnowledge(question.getId(), primary.getId(),
                List.of(), 2L));

        UserContext.set(1L, "owner", "USER");
        assertThrows(BizException.class, () -> knowledgeService.assignKnowledge(question.getId(), 999999L,
                List.of(), 1L));
    }

    private KnowledgePoint kp(String name) {
        KnowledgePoint kp = new KnowledgePoint();
        kp.setSubjectId(1L);
        kp.setName(name);
        kp.setLevel(1);
        kp.setSourceType("MANUAL");
        kp.setExamWeight(3);
        kp.setStatus(1);
        kp.setCreatedAt(LocalDateTime.now());
        kpMapper.insert(kp);
        return kp;
    }
}
