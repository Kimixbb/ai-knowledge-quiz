package com.knowpoint.knowledge.service;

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

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:knowledge-visibility;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;NON_KEYWORDS=USER,VALUE,KEY,YEAR,DAY,MONTH",
        "knowpoint.ai.provider=mock"
})
class KnowledgeVisibilityIntegrationTest {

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
    void privateBankQuestionsAreHiddenFromOtherUsers() {
        QuestionBank bank = new QuestionBank();
        bank.setName("私有题集");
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
        question.setContent("私有题目");
        question.setQuestionType("SINGLE_CHOICE");
        question.setStandardAnswer("A");
        question.setDifficulty(3);
        question.setStatus(1);
        question.setDeleted(0);
        question.setCreatorId(1L);
        question.setCreatedAt(LocalDateTime.now());
        question.setUpdatedAt(LocalDateTime.now());
        questionMapper.insert(question);

        KnowledgePoint kp = new KnowledgePoint();
        kp.setSubjectId(1L);
        kp.setName("私有知识点");
        kp.setLevel(1);
        kp.setSourceType("MANUAL");
        kp.setExamWeight(3);
        kp.setStatus(1);
        kp.setCreatedAt(LocalDateTime.now());
        kpMapper.insert(kp);

        QuestionKnowledge link = new QuestionKnowledge();
        link.setQuestionId(question.getId());
        link.setKnowledgeId(kp.getId());
        link.setConfidence(BigDecimal.ONE);
        link.setIsPrimary(1);
        qkMapper.insert(link);

        UserContext.set(1L, "owner", "USER");
        assertEquals(List.of(question.getId()), knowledgeService.questionIdsOf(kp.getId(), 1L));
        assertEquals(1, ((Number) knowledgeService.detail(kp.getId(), 1L).get("questionCount")).intValue());
        assertEquals(1, knowledgeService.coverage(bank.getId(), 1L).size());

        UserContext.set(2L, "other", "USER");
        assertTrue(knowledgeService.questionIdsOf(kp.getId(), 2L).isEmpty());
        assertEquals(0, ((Number) knowledgeService.detail(kp.getId(), 2L).get("questionCount")).intValue());
        assertThrows(BizException.class, () -> knowledgeService.coverage(bank.getId(), 2L));

        UserContext.set(99L, "admin", "ADMIN");
        assertEquals(1, knowledgeService.questionIdsOf(kp.getId(), 99L).size());
        assertEquals(1, knowledgeService.coverage(bank.getId(), 99L).size());
    }
}
