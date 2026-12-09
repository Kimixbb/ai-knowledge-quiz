package com.knowpoint.practice.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.knowpoint.practice.entity.PracticeSession;
import com.knowpoint.practice.entity.PracticeSessionQuestion;
import com.knowpoint.practice.mapper.PracticeSessionMapper;
import com.knowpoint.practice.mapper.PracticeSessionQuestionMapper;
import com.knowpoint.question.service.QuestionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:practice-persistence;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;NON_KEYWORDS=USER,VALUE,KEY,YEAR,DAY,MONTH",
        "knowpoint.ai.provider=mock"
})
class PracticeSessionPersistenceIntegrationTest {

    @Autowired
    private PracticeService practiceService;

    @Autowired
    private PracticeSessionMapper sessionMapper;

    @Autowired
    private PracticeSessionQuestionMapper sessionQuestionMapper;

    @Autowired
    private QuestionService questionService;

    @Autowired
    private PracticeSessionStore sessionStore;

    @Test
    void restoresSessionAndAnswerStateFromDatabase() {
        PracticeService.SessionVO session = practiceService.create("SEQUENTIAL", 1L, null, null, 3, 2L);
        PracticeSessionStore.SessionState created = new PracticeSessionStore(sessionMapper, sessionQuestionMapper)
                .get(session.sessionId());

        assertNotNull(sessionMapper.selectById(session.sessionId()));
        assertEquals(3L, sessionQuestionMapper.selectCount(new LambdaQueryWrapper<PracticeSessionQuestion>()
                .eq(PracticeSessionQuestion::getSessionId, session.sessionId())));
        assertNotNull(created);
        List<Long> questionIds = created.getQuestionIds();
        assertEquals(3, questionIds.size());

        Long firstId = questionIds.get(0);
        String standardAnswer = questionService.detail(firstId, true, 2L).getStandardAnswer();
        practiceService.submit(new PracticeService.AnswerReq(
                session.sessionId(), firstId, standardAnswer, 6, "SEQUENTIAL"), 2L);

        PracticeService.SessionStateVO restored = practiceService.sessionState(session.sessionId(), 2L);

        assertEquals(3, restored.total());
        assertEquals(1, restored.currentIndex());
        PracticeService.SessionQuestionVO answered = restored.questions().get(0);
        assertTrue(answered.answered());
        assertTrue(answered.correct());
        assertEquals(standardAnswer, answered.standardAnswer());
        assertEquals(standardAnswer, answered.question().getStandardAnswer());
        PracticeService.SessionQuestionVO unanswered = restored.questions().get(1);
        assertEquals(false, unanswered.answered());
        assertNull(unanswered.standardAnswer());
        assertNull(unanswered.question().getStandardAnswer());
        assertEquals(2, practiceService.summary(session.sessionId(), 2L).get("unanswered"));
    }

    @Test
    void touchesSessionAndRemovesExpiredState() throws Exception {
        PracticeService.SessionVO session = practiceService.create("SEQUENTIAL", 1L, null, null, 2, 2L);
        PracticeSession before = sessionMapper.selectById(session.sessionId());
        Thread.sleep(20);

        sessionStore.get(session.sessionId());
        PracticeSession touched = sessionMapper.selectById(session.sessionId());
        assertTrue(touched.getLastAccessAt().isAfter(before.getLastAccessAt()));

        touched.setLastAccessAt(LocalDateTime.now().minusHours(48));
        sessionMapper.updateById(touched);
        assertEquals(1, sessionStore.removeExpiredSessions());
        assertNull(sessionMapper.selectById(session.sessionId()));
        assertEquals(0L, sessionQuestionMapper.selectCount(new LambdaQueryWrapper<PracticeSessionQuestion>()
                .eq(PracticeSessionQuestion::getSessionId, session.sessionId())));
    }
}
