package com.knowpoint.practice.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.knowpoint.practice.entity.PracticeSession;
import com.knowpoint.practice.entity.PracticeSessionQuestion;
import com.knowpoint.practice.mapper.PracticeSessionMapper;
import com.knowpoint.practice.mapper.PracticeSessionQuestionMapper;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class PracticeSessionStore {

    private final PracticeSessionMapper sessionMapper;
    private final PracticeSessionQuestionMapper questionMapper;

    @Value("${knowpoint.practice.session-expire-hours:24}")
    private int sessionExpireHours;

    @Getter
    public static class SessionState {
        private final String id;
        private final Long userId;
        private final String mode;
        private final Long bankId;
        private final Long knowledgeId;
        private final List<Long> questionIds;

        public SessionState(String id, Long userId, String mode, Long bankId, Long knowledgeId,
                            List<Long> questionIds) {
            this.id = id;
            this.userId = userId;
            this.mode = mode;
            this.bankId = bankId;
            this.knowledgeId = knowledgeId;
            this.questionIds = questionIds;
        }
    }

    @Transactional
    public SessionState create(Long userId, String mode, Long bankId, Long knowledgeId, List<Long> questionIds) {
        String id = UUID.randomUUID().toString().replace("-", "");
        LocalDateTime now = LocalDateTime.now();
        PracticeSession session = new PracticeSession();
        session.setId(id);
        session.setUserId(userId);
        session.setMode(mode);
        session.setBankId(bankId);
        session.setKnowledgeId(knowledgeId);
        session.setTotalCount(questionIds.size());
        session.setCreatedAt(now);
        session.setLastAccessAt(now);
        sessionMapper.insert(session);

        for (int i = 0; i < questionIds.size(); i++) {
            PracticeSessionQuestion question = new PracticeSessionQuestion();
            question.setSessionId(id);
            question.setQuestionId(questionIds.get(i));
            question.setQuestionOrder(i);
            questionMapper.insert(question);
        }
        return new SessionState(id, userId, mode, bankId, knowledgeId, questionIds);
    }

    public SessionState get(String id) {
        if (id == null) {
            return null;
        }
        PracticeSession session = sessionMapper.selectById(id);
        if (session == null) {
            return null;
        }
        session.setLastAccessAt(LocalDateTime.now());
        sessionMapper.updateById(session);
        List<Long> questionIds = questionMapper.selectList(new LambdaQueryWrapper<PracticeSessionQuestion>()
                        .eq(PracticeSessionQuestion::getSessionId, id)
                        .orderByAsc(PracticeSessionQuestion::getQuestionOrder))
                .stream().map(PracticeSessionQuestion::getQuestionId).toList();
        return new SessionState(session.getId(), session.getUserId(), session.getMode(), session.getBankId(),
                session.getKnowledgeId(), questionIds);
    }

    @Scheduled(fixedDelayString = "${knowpoint.practice.session-cleanup-delay-ms:3600000}")
    @Transactional
    public int removeExpiredSessions() {
        LocalDateTime cutoff = LocalDateTime.now().minusHours(sessionExpireHours);
        List<PracticeSession> expired = sessionMapper.selectList(new LambdaQueryWrapper<PracticeSession>()
                .lt(PracticeSession::getLastAccessAt, cutoff));
        if (expired.isEmpty()) {
            return 0;
        }
        List<String> sessionIds = expired.stream().map(PracticeSession::getId).toList();
        questionMapper.delete(new LambdaQueryWrapper<PracticeSessionQuestion>()
                .in(PracticeSessionQuestion::getSessionId, sessionIds));
        return sessionMapper.delete(new LambdaQueryWrapper<PracticeSession>()
                .in(PracticeSession::getId, sessionIds));
    }

    @Transactional
    public void remove(String id) {
        questionMapper.delete(new LambdaQueryWrapper<PracticeSessionQuestion>()
                .eq(PracticeSessionQuestion::getSessionId, id));
        sessionMapper.deleteById(id);
    }
}
