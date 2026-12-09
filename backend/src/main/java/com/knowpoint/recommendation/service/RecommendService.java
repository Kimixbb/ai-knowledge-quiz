package com.knowpoint.recommendation.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.knowpoint.analysis.entity.UserKnowledge;
import com.knowpoint.analysis.mapper.UserKnowledgeMapper;
import com.knowpoint.bank.entity.QuestionBank;
import com.knowpoint.bank.mapper.QuestionBankMapper;
import com.knowpoint.knowledge.entity.KnowledgePoint;
import com.knowpoint.knowledge.entity.QuestionKnowledge;
import com.knowpoint.knowledge.mapper.KnowledgePointMapper;
import com.knowpoint.knowledge.mapper.QuestionKnowledgeMapper;
import com.knowpoint.practice.entity.AnswerRecord;
import com.knowpoint.practice.entity.WrongQuestion;
import com.knowpoint.practice.mapper.AnswerRecordMapper;
import com.knowpoint.practice.mapper.WrongQuestionMapper;
import com.knowpoint.question.entity.Question;
import com.knowpoint.question.mapper.QuestionMapper;
import com.knowpoint.recommendation.entity.RecommendationRecord;
import com.knowpoint.recommendation.mapper.RecommendationRecordMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 推荐引擎：S = 0.4W + 0.3E + 0.2T + 0.1N
 * W 薄弱度、E 错误程度、T 距离上次练习时间、N 是否新题。
 */
@Service
@RequiredArgsConstructor
public class RecommendService {

    private final QuestionMapper questionMapper;
    private final QuestionBankMapper bankMapper;
    private final QuestionKnowledgeMapper qkMapper;
    private final KnowledgePointMapper kpMapper;
    private final UserKnowledgeMapper ukMapper;
    private final WrongQuestionMapper wrongMapper;
    private final AnswerRecordMapper answerMapper;
    private final RecommendationRecordMapper recMapper;

    public record RecVO(Long recordId, Long questionId, String content, String kpName,
                        String category, String reason, double priority) {
    }

    @Transactional
    public List<RecVO> generate(Long userId, int size) {
        int n = Math.max(1, Math.min(size, 50));
        List<QuestionBank> banks = bankMapper.selectList(new LambdaQueryWrapper<QuestionBank>()
                .eq(QuestionBank::getStatus, 1)
                .and(w -> w.eq(QuestionBank::getVisibility, "PUBLIC").or().eq(QuestionBank::getOwnerId, userId)));
        List<Long> bankIds = banks.stream().map(QuestionBank::getId).toList();
        if (bankIds.isEmpty()) {
            return List.of();
        }

        List<Question> pool = questionMapper.selectList(new LambdaQueryWrapper<Question>()
                .eq(Question::getStatus, 1)
                .in(Question::getBankId, bankIds)
                .orderByDesc(Question::getId)
                .last("limit 300"));
        if (pool.isEmpty()) {
            return List.of();
        }
        List<Long> qids = pool.stream().map(Question::getId).toList();

        Map<Long, Long> primaryKp = new HashMap<>();
        List<QuestionKnowledge> links = qkMapper.selectList(new LambdaQueryWrapper<QuestionKnowledge>()
                .in(QuestionKnowledge::getQuestionId, qids));
        for (QuestionKnowledge link : links) {
            Long current = primaryKp.get(link.getQuestionId());
            if (current == null || (link.getIsPrimary() != null && link.getIsPrimary() == 1)) {
                primaryKp.put(link.getQuestionId(), link.getKnowledgeId());
            }
        }

        Map<Long, Double> mastery = new HashMap<>();
        for (UserKnowledge uk : ukMapper.selectList(new LambdaQueryWrapper<UserKnowledge>()
                .eq(UserKnowledge::getUserId, userId))) {
            mastery.put(uk.getKnowledgeId(), uk.getMasteryScore() == null ? 0 : uk.getMasteryScore().doubleValue());
        }

        Map<Long, Integer> wrongMap = new HashMap<>();
        for (WrongQuestion w : wrongMapper.selectList(new LambdaQueryWrapper<WrongQuestion>()
                .eq(WrongQuestion::getUserId, userId).eq(WrongQuestion::getIsMastered, 0))) {
            wrongMap.put(w.getQuestionId(), w.getWrongCount() == null ? 1 : w.getWrongCount());
        }

        Map<Long, LocalDateTime> lastAnswered = new HashMap<>();
        List<AnswerRecord> records = answerMapper.selectList(new LambdaQueryWrapper<AnswerRecord>()
                .eq(AnswerRecord::getUserId, userId)
                .orderByDesc(AnswerRecord::getAnsweredAt)
                .last("limit 500"));
        for (AnswerRecord r : records) {
            lastAnswered.putIfAbsent(r.getQuestionId(), r.getAnsweredAt());
        }

        Map<Long, KnowledgePoint> kpMap = new HashMap<>();
        if (!primaryKp.isEmpty()) {
            for (KnowledgePoint kp : kpMapper.selectBatchIds(primaryKp.values().stream().distinct().toList())) {
                kpMap.put(kp.getId(), kp);
            }
        }

        LocalDateTime now = LocalDateTime.now();
        List<Scored> scored = new ArrayList<>();
        for (Question q : pool) {
            Long kpId = primaryKp.get(q.getId());
            double m = kpId == null ? 40 : mastery.getOrDefault(kpId, 0.0);
            double w = kpId == null ? 60 : 100 - m;
            int wrongCount = wrongMap.getOrDefault(q.getId(), 0);
            double e = Math.min(100, wrongCount * 30.0);
            LocalDateTime last = lastAnswered.get(q.getId());
            double t = last == null ? 100 : Math.min(100, ChronoUnit.DAYS.between(last, now) * 15.0);
            double nn = last == null ? 100 : 0;

            double score = 0.4 * w + 0.3 * e + 0.2 * t + 0.1 * nn;
            String reason = buildReason(kpId == null ? "综合知识" : kpMap.getOrDefault(kpId, new KnowledgePoint()).getName(),
                    m, wrongCount, last, now);
            String category = categoryOf(m, wrongCount, last, now);
            scored.add(new Scored(q.getId(), score, reason, category, kpId));
        }

        scored.sort(Comparator.comparingDouble(Scored::score).reversed());

        // 多样性：同一知识点最多占 40%
        int maxPerKp = Math.max(1, n * 4 / 10);
        Map<Long, Integer> kpCount = new HashMap<>();
        List<Scored> picked = new ArrayList<>();
        for (Scored s : scored) {
            if (picked.size() >= n) {
                break;
            }
            Long key = s.kpId() == null ? -1L : s.kpId();
            int used = kpCount.getOrDefault(key, 0);
            if (used >= maxPerKp && scored.size() > n) {
                continue;
            }
            kpCount.put(key, used + 1);
            picked.add(s);
        }

        String batch = UUID.randomUUID().toString().replace("-", "");
        List<RecVO> result = new ArrayList<>();
        for (Scored s : picked) {
            RecommendationRecord rec = new RecommendationRecord();
            rec.setUserId(userId);
            rec.setQuestionId(s.questionId());
            rec.setKnowledgeId(s.kpId());
            rec.setReason(s.reason());
            rec.setPriority(BigDecimal.valueOf(s.score()).setScale(2, RoundingMode.HALF_UP));
            rec.setStatus("PENDING");
            rec.setBatchNo(batch);
            rec.setCreatedAt(LocalDateTime.now());
            recMapper.insert(rec);
            Question q = pool.stream().filter(x -> x.getId().equals(s.questionId())).findFirst().orElse(null);
            result.add(new RecVO(rec.getId(), s.questionId(), q == null ? "" : q.getContent(),
                    kpMap.getOrDefault(s.kpId(), new KnowledgePoint()).getName(),
                    s.category(), s.reason(), Math.round(s.score() * 10) / 10.0));
        }
        return result;
    }

    private String categoryOf(double mastery, int wrongCount, LocalDateTime last, LocalDateTime now) {
        if (wrongCount > 0) {
            return "WRONG";
        }
        if (mastery < 60) {
            return "WEAK";
        }
        if (last != null && ChronoUnit.DAYS.between(last, now) >= 7) {
            return "REVIEW";
        }
        return "NEW";
    }

    private String buildReason(String kpName, double mastery, int wrongCount, LocalDateTime last, LocalDateTime now) {
        if (wrongCount > 0) {
            return "你在这道题上错了 " + wrongCount + " 次，建议重新做一遍";
        }
        if (mastery < 60) {
            return "「" + kpName + "」掌握度仅 " + Math.round(mastery) + " 分，优先补齐短板";
        }
        if (last != null && ChronoUnit.DAYS.between(last, now) >= 7) {
            return "上次练习已过 " + ChronoUnit.DAYS.between(last, now) + " 天，按遗忘规律该复习了";
        }
        return "换一道「" + kpName + "」的新题，检验是否真的掌握";
    }

    private record Scored(Long questionId, double score, String reason, String category, Long kpId) {
    }

    @Transactional
    public void complete(Long recordId, Long userId) {
        RecommendationRecord rec = recMapper.selectById(recordId);
        if (rec == null || !userId.equals(rec.getUserId())) {
            return;
        }
        rec.setStatus("DONE");
        rec.setCompletedAt(LocalDateTime.now());
        recMapper.updateById(rec);
    }

    public List<Map<String, Object>> latestBatch(Long userId) {
        List<RecommendationRecord> list = recMapper.selectList(new LambdaQueryWrapper<RecommendationRecord>()
                .eq(RecommendationRecord::getUserId, userId)
                .eq(RecommendationRecord::getStatus, "PENDING")
                .orderByDesc(RecommendationRecord::getId)
                .last("limit 20"));
        List<Map<String, Object>> result = new ArrayList<>();
        for (RecommendationRecord rec : list) {
            Question q = questionMapper.selectById(rec.getQuestionId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", rec.getId());
            m.put("questionId", rec.getQuestionId());
            m.put("content", q == null ? "" : q.getContent());
            m.put("reason", rec.getReason());
            m.put("priority", rec.getPriority());
            m.put("knowledgeName", rec.getKnowledgeId() == null ? null
                    : kpMapper.selectById(rec.getKnowledgeId()) == null ? null
                    : kpMapper.selectById(rec.getKnowledgeId()).getName());
            result.add(m);
        }
        return result;
    }
}
