package com.knowpoint.practice.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.knowpoint.practice.entity.AnswerRecord;
import com.knowpoint.practice.entity.WrongQuestion;
import com.knowpoint.practice.mapper.AnswerRecordMapper;
import com.knowpoint.practice.mapper.WrongQuestionMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.AutowireCapableBeanFactory;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:practice-idempotency;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;NON_KEYWORDS=USER,VALUE,KEY,YEAR,DAY,MONTH",
        "knowpoint.ai.provider=mock"
})
class PracticeServiceIdempotencyIntegrationTest {

    @Autowired
    private PracticeService practiceService;

    @Autowired
    private AutowireCapableBeanFactory beanFactory;

    @Autowired
    private AnswerRecordMapper answerMapper;

    @Autowired
    private WrongQuestionMapper wrongMapper;

    @Test
    void repeatedSubmitReturnsFirstAnswerWithoutUpdatingStatistics() {
        PracticeService.SessionVO session = practiceService.create("SINGLE", null, null, 1L, 1, 2L);
        PracticeService.AnswerResultVO first = practiceService.submit(
                new PracticeService.AnswerReq(session.sessionId(), 1L, "Z", 3, "SINGLE"), 2L);

        PracticeService.AnswerResultVO repeated = practiceService.submit(
                new PracticeService.AnswerReq(session.sessionId(), 1L, first.standardAnswer(), 30, "SINGLE"), 2L);

        assertFalse(first.correct());
        assertFalse(repeated.correct());
        assertEquals("Z", repeated.selectedAnswer());
        assertEquals(first.standardAnswer(), repeated.standardAnswer());
        assertEquals(1L, answerCount(session.sessionId(), 1L));
        WrongQuestion wrong = wrongMapper.selectOne(new LambdaQueryWrapper<WrongQuestion>()
                .eq(WrongQuestion::getUserId, 2L)
                .eq(WrongQuestion::getQuestionId, 1L));
        assertEquals(1, wrong.getWrongCount());
    }

    @Test
    void concurrentSubmitsCreateOnlyOneAnswer() throws Exception {
        PracticeService.SessionVO session = practiceService.create("SINGLE", null, null, 2L, 1, 2L);
        ExecutorService executor = Executors.newFixedThreadPool(8);
        try {
            List<Callable<PracticeService.AnswerResultVO>> tasks = IntStream.range(0, 8)
                    .mapToObj(i -> (Callable<PracticeService.AnswerResultVO>) () -> practiceService.submit(
                            new PracticeService.AnswerReq(session.sessionId(), 2L, "A", 2, "SINGLE"), 2L))
                    .toList();
            List<Future<PracticeService.AnswerResultVO>> results = executor.invokeAll(tasks);

            for (Future<PracticeService.AnswerResultVO> result : results) {
                assertEquals("A", result.get().selectedAnswer());
            }
            assertEquals(1L, answerCount(session.sessionId(), 2L));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void independentServiceInstancesReturnFirstAnswerOnUniqueConflict() throws Exception {
        PracticeService secondService = beanFactory.createBean(PracticeService.class);
        PracticeService.SessionVO session = practiceService.create("SINGLE", null, null, 3L, 1, 2L);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Callable<PracticeService.AnswerResultVO>> tasks = List.of(
                    () -> practiceService.submit(new PracticeService.AnswerReq(
                            session.sessionId(), 3L, "A", 2, "SINGLE"), 2L),
                    () -> secondService.submit(new PracticeService.AnswerReq(
                            session.sessionId(), 3L, "A", 2, "SINGLE"), 2L));
            List<Future<PracticeService.AnswerResultVO>> results = executor.invokeAll(tasks);

            for (Future<PracticeService.AnswerResultVO> result : results) {
                assertEquals("A", result.get().selectedAnswer());
            }
            assertEquals(1L, answerCount(session.sessionId(), 3L));
        } finally {
            executor.shutdownNow();
        }
    }

    private long answerCount(String sessionId, Long questionId) {
        return answerMapper.selectCount(new LambdaQueryWrapper<AnswerRecord>()
                .eq(AnswerRecord::getSessionId, sessionId)
                .eq(AnswerRecord::getQuestionId, questionId));
    }
}
