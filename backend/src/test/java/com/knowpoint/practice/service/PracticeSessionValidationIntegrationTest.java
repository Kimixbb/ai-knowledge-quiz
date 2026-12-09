package com.knowpoint.practice.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.knowpoint.common.exception.BizException;
import com.knowpoint.practice.entity.AnswerRecord;
import com.knowpoint.practice.entity.WrongQuestion;
import com.knowpoint.practice.mapper.AnswerRecordMapper;
import com.knowpoint.practice.mapper.WrongQuestionMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:practice-session-validation;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;NON_KEYWORDS=USER,VALUE,KEY,YEAR,DAY,MONTH",
        "knowpoint.ai.provider=mock"
})
class PracticeSessionValidationIntegrationTest {

    @Autowired
    private PracticeService practiceService;

    @Autowired
    private PracticeSessionStore sessionStore;

    @Autowired
    private AnswerRecordMapper answerMapper;

    @Autowired
    private WrongQuestionMapper wrongMapper;

    @Test
    void rejectsQuestionOutsideSessionWithoutWritingStatistics() {
        PracticeService.SessionVO session = practiceService.create("SINGLE", null, null, 1L, 1, 2L);

        BizException error = assertThrows(BizException.class, () -> practiceService.submit(
                new PracticeService.AnswerReq(session.sessionId(), 2L, "A", 2, "SINGLE"), 2L));

        assertEquals(400, error.getCode());
        assertEquals("题目不属于当前练习会话", error.getMessage());
        assertEquals(0L, sessionAnswerCount(session.sessionId()));
        assertEquals(0L, wrongMapper.selectCount(new LambdaQueryWrapper<WrongQuestion>()
                .eq(WrongQuestion::getUserId, 2L)
                .eq(WrongQuestion::getQuestionId, 2L)));
    }

    @Test
    void rejectsAnotherUsersSession() {
        PracticeService.SessionVO session = practiceService.create("SINGLE", null, null, 1L, 1, 2L);

        BizException error = assertThrows(BizException.class, () -> practiceService.submit(
                new PracticeService.AnswerReq(session.sessionId(), 1L, "A", 2, "SINGLE"), 1L));

        assertEquals(404, error.getCode());
        assertEquals(0L, sessionAnswerCount(session.sessionId()));
    }

    @Test
    void rejectsExpiredSession() {
        PracticeService.SessionVO session = practiceService.create("SINGLE", null, null, 1L, 1, 2L);
        sessionStore.remove(session.sessionId());

        BizException error = assertThrows(BizException.class, () -> practiceService.submit(
                new PracticeService.AnswerReq(session.sessionId(), 1L, "A", 2, "SINGLE"), 2L));

        assertEquals(404, error.getCode());
        assertEquals(0L, sessionAnswerCount(session.sessionId()));
    }

    private long sessionAnswerCount(String sessionId) {
        return answerMapper.selectCount(new LambdaQueryWrapper<AnswerRecord>()
                .eq(AnswerRecord::getSessionId, sessionId));
    }
}
