package com.knowpoint.practice.service;

import com.knowpoint.common.exception.BizException;
import com.knowpoint.bank.entity.QuestionBank;
import com.knowpoint.bank.mapper.QuestionBankMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:practice-random;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;NON_KEYWORDS=USER,VALUE,KEY,YEAR,DAY,MONTH",
        "knowpoint.ai.provider=mock"
})
class PracticeServiceRandomIntegrationTest {

    @Autowired
    private PracticeService practiceService;

    @Autowired
    private PracticeSessionStore sessionStore;

    @Autowired
    private QuestionBankMapper bankMapper;

    @Test
    void createsRandomSessionWithDistinctQuestions() {
        PracticeService.SessionVO session = practiceService.create("RANDOM", 1L, null, null, 10, 2L);

        assertEquals(10, session.total());
        assertNotNull(session.first());
        var state = sessionStore.get(session.sessionId());
        assertNotNull(state);
        assertEquals(10, state.getQuestionIds().stream().distinct().count());
    }

    @Test
    void rejectsEmptyBank() {
        QuestionBank bank = new QuestionBank();
        bank.setName("空题库");
        bank.setSubjectId(1L);
        bank.setOwnerId(2L);
        bank.setVisibility("PRIVATE");
        bank.setStatus(1);
        bank.setQuestionCount(0);
        bank.setCreatedAt(LocalDateTime.now());
        bank.setUpdatedAt(LocalDateTime.now());
        bank.setDeleted(0);
        bankMapper.insert(bank);

        BizException error = assertThrows(BizException.class,
                () -> practiceService.create("RANDOM", bank.getId(), null, null, 10, 2L));

        assertEquals("该模式下暂时没有可用题目，请先导入题库或换个模式", error.getMessage());
    }
}
