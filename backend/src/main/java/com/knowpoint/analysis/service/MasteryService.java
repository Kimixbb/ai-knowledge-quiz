package com.knowpoint.analysis.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.knowpoint.analysis.entity.UserKnowledge;
import com.knowpoint.analysis.mapper.UserKnowledgeMapper;
import com.knowpoint.knowledge.entity.KnowledgePoint;
import com.knowpoint.knowledge.entity.QuestionKnowledge;
import com.knowpoint.knowledge.mapper.KnowledgePointMapper;
import com.knowpoint.knowledge.mapper.QuestionKnowledgeMapper;
import com.knowpoint.practice.entity.AnswerRecord;
import com.knowpoint.practice.mapper.AnswerRecordMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 知识点掌握度：M = 0.5A + 0.3R + 0.2C（可解释规则版）
 * A=近期正确率，R=历史正确率，C=连续答对表现；答题数不足 3 次时最高只给到 60 分。
 */
@Service
@RequiredArgsConstructor
public class MasteryService {

    private final UserKnowledgeMapper ukMapper;
    private final AnswerRecordMapper answerMapper;
    private final QuestionKnowledgeMapper qkMapper;
    private final KnowledgePointMapper kpMapper;

    public record MasteryVO(Long knowledgeId, String name, Integer weight, int total, int correct,
                            double score, String status, LocalDateTime lastPracticeAt) {
    }

    @Transactional
    public void recalcByQuestion(Long userId, Long questionId) {
        List<QuestionKnowledge> links = qkMapper.selectList(new LambdaQueryWrapper<QuestionKnowledge>()
                .eq(QuestionKnowledge::getQuestionId, questionId));
        for (QuestionKnowledge link : links) {
            recalc(userId, link.getKnowledgeId());
        }
    }

    @Transactional
    public void recalc(Long userId, Long kpId) {
        List<Long> qids = qkMapper.selectList(new LambdaQueryWrapper<QuestionKnowledge>()
                        .eq(QuestionKnowledge::getKnowledgeId, kpId)).stream()
                .map(QuestionKnowledge::getQuestionId).distinct().toList();

        UserKnowledge uk = ukMapper.selectOne(new LambdaQueryWrapper<UserKnowledge>()
                .eq(UserKnowledge::getUserId, userId)
                .eq(UserKnowledge::getKnowledgeId, kpId));
        if (uk == null) {
            uk = new UserKnowledge();
            uk.setUserId(userId);
            uk.setKnowledgeId(kpId);
            uk.setTotalCount(0);
            uk.setCorrectCount(0);
            uk.setMasteryScore(BigDecimal.ZERO);
            uk.setMasteryStatus("WEAK");
            uk.setUpdatedAt(LocalDateTime.now());
        }
        if (qids.isEmpty()) {
            save(uk);
            return;
        }

        Long total = answerMapper.selectCount(new LambdaQueryWrapper<AnswerRecord>()
                .eq(AnswerRecord::getUserId, userId)
                .in(AnswerRecord::getQuestionId, qids));
        Long correct = answerMapper.selectCount(new LambdaQueryWrapper<AnswerRecord>()
                .eq(AnswerRecord::getUserId, userId)
                .eq(AnswerRecord::getIsCorrect, 1)
                .in(AnswerRecord::getQuestionId, qids));

        List<AnswerRecord> recent = answerMapper.selectList(new LambdaQueryWrapper<AnswerRecord>()
                .eq(AnswerRecord::getUserId, userId)
                .in(AnswerRecord::getQuestionId, qids)
                .orderByDesc(AnswerRecord::getAnsweredAt)
                .last("limit 20"));

        int t = total == null ? 0 : total.intValue();
        int c = correct == null ? 0 : correct.intValue();
        int a = 0;
        int streak = 0;
        if (!recent.isEmpty()) {
            int recentCorrect = 0;
            for (AnswerRecord r : recent) {
                if (r.getIsCorrect() != null && r.getIsCorrect() == 1) {
                    recentCorrect++;
                }
            }
            a = (int) Math.round(recentCorrect * 100.0 / recent.size());
            for (AnswerRecord r : recent) {
                if (r.getIsCorrect() != null && r.getIsCorrect() == 1) {
                    streak++;
                } else {
                    break;
                }
            }
        }
        int rScore = t == 0 ? 0 : (int) Math.round(c * 100.0 / t);
        int cScore = Math.min(streak, 5) * 20;

        double m = 0.5 * a + 0.3 * rScore + 0.2 * cScore;
        if (t < 3) {
            m = Math.min(m, 60);
        }
        m = Math.max(0, Math.min(100, m));

        uk.setTotalCount(t);
        uk.setCorrectCount(c);
        uk.setMasteryScore(BigDecimal.valueOf(m).setScale(2, RoundingMode.HALF_UP));
        uk.setMasteryStatus(status(m));
        uk.setLastPracticeAt(recent.isEmpty() ? uk.getLastPracticeAt() : recent.get(0).getAnsweredAt());
        uk.setUpdatedAt(LocalDateTime.now());
        save(uk);
    }

    private void save(UserKnowledge uk) {
        if (uk.getId() == null) {
            ukMapper.insert(uk);
        } else {
            ukMapper.updateById(uk);
        }
    }

    public static String status(double score) {
        if (score < 60) {
            return "WEAK";
        }
        if (score < 80) {
            return "CONSOLIDATING";
        }
        return "MASTERED";
    }

    public List<MasteryVO> list(Long userId) {
        List<UserKnowledge> rows = ukMapper.selectList(new LambdaQueryWrapper<UserKnowledge>()
                .eq(UserKnowledge::getUserId, userId));
        List<MasteryVO> result = new ArrayList<>();
        for (UserKnowledge uk : rows) {
            KnowledgePoint kp = kpMapper.selectById(uk.getKnowledgeId());
            if (kp == null) {
                continue;
            }
            result.add(new MasteryVO(kp.getId(), kp.getName(), kp.getExamWeight(),
                    uk.getTotalCount() == null ? 0 : uk.getTotalCount(),
                    uk.getCorrectCount() == null ? 0 : uk.getCorrectCount(),
                    uk.getMasteryScore() == null ? 0 : uk.getMasteryScore().doubleValue(),
                    uk.getMasteryStatus(), uk.getLastPracticeAt()));
        }
        result.sort(Comparator.comparingDouble(MasteryVO::score));
        return result;
    }

    public UserKnowledge find(Long userId, Long kpId) {
        return ukMapper.selectOne(new LambdaQueryWrapper<UserKnowledge>()
                .eq(UserKnowledge::getUserId, userId)
                .eq(UserKnowledge::getKnowledgeId, kpId));
    }
}
