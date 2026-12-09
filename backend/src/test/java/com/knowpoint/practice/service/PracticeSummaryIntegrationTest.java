package com.knowpoint.practice.service;

import com.knowpoint.common.exception.BizException;
import com.knowpoint.question.service.QuestionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:practice-summary;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;NON_KEYWORDS=USER,VALUE,KEY,YEAR,DAY,MONTH",
        "knowpoint.ai.provider=mock"
})
class PracticeSummaryIntegrationTest {

    @Autowired
    private PracticeService practiceService;

    @Autowired
    private PracticeSessionStore sessionStore;

    @Autowired
    private QuestionService questionService;

    @Test
    void summaryUsesSessionSizeAndFirstAnswers() {
        PracticeService.SessionVO session = practiceService.create("SEQUENTIAL", 1L, null, null, 3, 2L);
        List<Long> questionIds = sessionStore.get(session.sessionId()).getQuestionIds();
        Long firstId = questionIds.get(0);
        Long secondId = questionIds.get(1);
        String firstAnswer = questionService.detail(firstId, true, 2L).getStandardAnswer();

        practiceService.submit(new PracticeService.AnswerReq(
                session.sessionId(), firstId, firstAnswer, 5, "SEQUENTIAL"), 2L);
        PracticeService.AnswerResultVO second = practiceService.submit(new PracticeService.AnswerReq(
                session.sessionId(), secondId, "Z", 7, "SEQUENTIAL"), 2L);
        practiceService.submit(new PracticeService.AnswerReq(
                session.sessionId(), secondId, second.standardAnswer(), 100, "SEQUENTIAL"), 2L);

        Map<String, Object> summary = practiceService.summary(session.sessionId(), 2L);

        assertEquals(3, summary.get("total"));
        assertEquals(2, summary.get("answered"));
        assertEquals(1, summary.get("unanswered"));
        assertEquals(1, summary.get("correct"));
        assertEquals(33.3, summary.get("accuracy"));
        assertEquals(12, summary.get("durationSeconds"));
        assertEquals(List.of(secondId), summary.get("wrongQuestionIds"));
    }

    @Test
    void summaryRejectsUnknownSession() {
        BizException error = assertThrows(BizException.class,
                () -> practiceService.summary("missing-session", 2L));

        assertEquals(404, error.getCode());
    }
}
