package com.knowpoint.exam.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowpoint.analysis.service.MasteryService;
import com.knowpoint.bank.entity.QuestionBank;
import com.knowpoint.bank.mapper.QuestionBankMapper;
import com.knowpoint.common.exception.BizException;
import com.knowpoint.exam.entity.ExamRecord;
import com.knowpoint.exam.mapper.ExamRecordMapper;
import com.knowpoint.knowledge.entity.KnowledgePoint;
import com.knowpoint.knowledge.entity.QuestionKnowledge;
import com.knowpoint.knowledge.mapper.KnowledgePointMapper;
import com.knowpoint.knowledge.mapper.QuestionKnowledgeMapper;
import com.knowpoint.practice.service.PracticeService;
import com.knowpoint.question.entity.Question;
import com.knowpoint.question.mapper.QuestionMapper;
import com.knowpoint.question.service.QuestionService;
import com.knowpoint.question.vo.QuestionVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 模拟考试：从题库随机抽题，限时作答，交卷统一判分。
 * 科目一规则默认 100 题 / 45 分钟 / 90 分及格。
 */
@Service
@RequiredArgsConstructor
public class ExamService {

    private final QuestionMapper questionMapper;
    private final QuestionBankMapper bankMapper;
    private final QuestionService questionService;
    private final PracticeService practiceService;
    private final MasteryService masteryService;
    private final ExamRecordMapper recordMapper;
    private final QuestionKnowledgeMapper qkMapper;
    private final KnowledgePointMapper kpMapper;
    private final ObjectMapper objectMapper;

    private final Map<String, ExamSession> sessions = new ConcurrentHashMap<>();

    public record ExamSession(String id, Long userId, Long bankId, List<Long> questionIds,
                              LocalDateTime startedAt, int minutes) {
    }

    public record StartVO(String examId, int total, int minutes, LocalDateTime startedAt, List<QuestionVO> questions) {
    }

    public record AnswerItem(Long questionId, String selectedAnswer) {
    }

    public record SubmitReq(List<AnswerItem> answers, Integer durationSeconds) {
    }

    public record KpStat(Long knowledgeId, String name, int total, int correct, double accuracy) {
    }

    public record ResultVO(Long recordId, int score, int total, int correct, int wrong, boolean passed,
                           int durationSeconds, List<KpStat> kpStats, List<Long> wrongQuestionIds) {
    }

    public record RecordVO(Long id, int score, int total, int correct, boolean passed,
                           int durationSeconds, LocalDateTime finishedAt) {
    }

    @Transactional
    public StartVO start(Long userId, Long bankId, Integer count, Integer minutes) {
        int size = count == null ? 100 : Math.max(1, Math.min(count, 200));
        int limitMinutes = minutes == null ? 45 : Math.max(1, Math.min(minutes, 180));

        List<QuestionBank> banks = resolveBanks(userId, bankId);
        if (banks.isEmpty()) {
            throw new BizException("没有可用的题库，请先创建或导入题目");
        }
        List<Long> bankIds = banks.stream().map(QuestionBank::getId).toList();
        List<Long> ids = questionMapper.selectList(new LambdaQueryWrapper<Question>()
                        .in(Question::getBankId, bankIds)
                        .eq(Question::getStatus, 1))
                .stream().map(Question::getId).collect(Collectors.toCollection(ArrayList::new));
        if (ids.isEmpty()) {
            throw new BizException("题库里还没有可用题目");
        }
        Collections.shuffle(ids);
        ids = ids.stream().limit(size).toList();

        String examId = UUID.randomUUID().toString().replace("-", "");
        ExamSession session = new ExamSession(examId, userId, bankId, ids, LocalDateTime.now(), limitMinutes);
        sessions.put(examId, session);

        List<QuestionVO> questions = ids.stream()
                .map(id -> questionService.detail(id, false, userId))
                .toList();
        return new StartVO(examId, ids.size(), limitMinutes, session.startedAt(), questions);
    }

    @Transactional
    public ResultVO submit(String examId, Long userId, List<AnswerItem> answers, Integer durationSeconds) {
        ExamSession session = sessions.get(examId);
        if (session == null || !session.userId().equals(userId)) {
            throw new BizException(404, "考试已结束或不存在，请重新开始");
        }

        Map<Long, String> selectedMap = new HashMap<>();
        if (answers != null) {
            for (AnswerItem item : answers) {
                if (item != null && item.questionId() != null && item.selectedAnswer() != null
                        && !item.selectedAnswer().isBlank()) {
                    selectedMap.put(item.questionId(), item.selectedAnswer().trim().toUpperCase());
                }
            }
        }

        int correct = 0;
        List<Long> wrongIds = new ArrayList<>();
        List<Map<String, Object>> details = new ArrayList<>();
        Map<Long, int[]> kpAgg = new LinkedHashMap<>();
        Set<Long> kpIds = new HashSet<>();

        for (Long qid : session.questionIds()) {
            String selected = selectedMap.get(qid);
            // 未作答也记一次错误作答：成绩按错计，同时保证错题全部进入错题本
            boolean ok = practiceService.record(userId, qid,
                    selected == null ? "" : selected, examId, "EXAM", 0, false);
            if (ok) {
                correct++;
            } else {
                wrongIds.add(qid);
            }
            Long kpId = primaryKp(qid);
            if (kpId != null) {
                kpIds.add(kpId);
                int[] agg = kpAgg.computeIfAbsent(kpId, k -> new int[]{0, 0});
                agg[0]++;
                if (ok) {
                    agg[1]++;
                }
            }
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("questionId", qid);
            d.put("selected", selected == null ? "" : selected);
            d.put("correct", ok);
            details.add(d);
        }

        // 考试结束后统一重算相关知识点掌握度，避免逐题重复计算
        for (Long kpId : kpIds) {
            masteryService.recalc(userId, kpId);
        }

        int total = session.questionIds().size();
        int score = total == 0 ? 0 : (int) Math.round(correct * 100.0 / total);
        boolean passed = score >= 90;

        int used = durationSeconds == null ? 0
                : Math.max(0, Math.min(durationSeconds, session.minutes() * 60));
        if (used == 0) {
            used = (int) Math.min(session.minutes() * 60L,
                    Math.max(1, Duration.between(session.startedAt(), LocalDateTime.now()).getSeconds()));
        }

        Map<Long, KnowledgePoint> kpMap = kpIds.isEmpty() ? Map.of()
                : kpMapper.selectBatchIds(kpIds).stream()
                    .collect(Collectors.toMap(KnowledgePoint::getId, k -> k));
        List<KpStat> stats = new ArrayList<>();
        kpAgg.forEach((kpId, agg) -> {
            KnowledgePoint kp = kpMap.get(kpId);
            double accuracy = agg[0] == 0 ? 0 : Math.round(agg[1] * 1000.0 / agg[0]) / 10.0;
            stats.add(new KpStat(kpId, kp == null ? "未分类" : kp.getName(), agg[0], agg[1], accuracy));
        });
        stats.sort((a, b) -> Double.compare(a.accuracy(), b.accuracy()));

        ExamRecord record = new ExamRecord();
        record.setUserId(userId);
        record.setBankId(session.bankId());
        record.setTotalCount(total);
        record.setCorrectCount(correct);
        record.setScore(score);
        record.setPassed(passed ? 1 : 0);
        record.setDurationSeconds(used);
        record.setStartedAt(session.startedAt());
        record.setFinishedAt(LocalDateTime.now());
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("answers", details);
        payload.put("kpStats", stats);
        try {
            record.setDetail(objectMapper.writeValueAsString(payload));
        } catch (Exception e) {
            record.setDetail("{}");
        }
        recordMapper.insert(record);

        sessions.remove(examId);
        return new ResultVO(record.getId(), score, total, correct, total - correct, passed, used, stats, wrongIds);
    }

    public List<RecordVO> records(Long userId, int limit) {        List<ExamRecord> list = recordMapper.selectList(new LambdaQueryWrapper<ExamRecord>()
                .eq(ExamRecord::getUserId, userId)
                .orderByDesc(ExamRecord::getId)
                .last("limit " + Math.max(1, Math.min(limit, 50))));
        return list.stream()
                .map(r -> new RecordVO(r.getId(), r.getScore() == null ? 0 : r.getScore(),
                        r.getTotalCount() == null ? 0 : r.getTotalCount(),
                        r.getCorrectCount() == null ? 0 : r.getCorrectCount(),
                        r.getPassed() != null && r.getPassed() == 1,
                        r.getDurationSeconds() == null ? 0 : r.getDurationSeconds(),
                        r.getFinishedAt()))
                .toList();
    }

    public Map<String, Object> recordDetail(Long id, Long userId) {
        ExamRecord r = recordMapper.selectById(id);
        if (r == null || !userId.equals(r.getUserId())) {
            throw BizException.notFound("考试记录");
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.getId());
        m.put("score", r.getScore() == null ? 0 : r.getScore());
        m.put("total", r.getTotalCount() == null ? 0 : r.getTotalCount());
        m.put("correct", r.getCorrectCount() == null ? 0 : r.getCorrectCount());
        m.put("passed", r.getPassed() != null && r.getPassed() == 1);
        m.put("durationSeconds", r.getDurationSeconds() == null ? 0 : r.getDurationSeconds());
        m.put("finishedAt", r.getFinishedAt());

        List<Map<String, Object>> answers = new ArrayList<>();
        List<Map<String, Object>> kpStats = new ArrayList<>();
        try {
            JsonNode root = objectMapper.readTree(r.getDetail() == null ? "{}" : r.getDetail());
            // 兼容旧格式：早期只存了作答数组
            JsonNode answerNodes = root.isArray() ? root : root.path("answers");
            for (JsonNode a : answerNodes) {
                long qid = a.path("questionId").asLong();
                Question q = questionMapper.selectById(qid);
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("questionId", qid);
                item.put("selected", a.path("selected").asText(""));
                item.put("correct", a.path("correct").asBoolean(false));
                item.put("content", q == null ? "题目已删除" : q.getContent());
                item.put("standardAnswer", q == null ? "" : q.getStandardAnswer());
                answers.add(item);
            }
            for (JsonNode k : root.path("kpStats")) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("knowledgeId", k.path("knowledgeId").asLong());
                item.put("name", k.path("name").asText(""));
                item.put("total", k.path("total").asInt());
                item.put("correct", k.path("correct").asInt());
                item.put("accuracy", k.path("accuracy").asDouble());
                kpStats.add(item);
            }
        } catch (Exception e) {
            // 历史记录的 detail 可能为空或格式较旧，忽略即可
        }
        m.put("answers", answers);
        m.put("kpStats", kpStats);
        return m;
    }

    private Long primaryKp(Long questionId) {        List<QuestionKnowledge> links = qkMapper.selectList(new LambdaQueryWrapper<QuestionKnowledge>()
                .eq(QuestionKnowledge::getQuestionId, questionId)
                .orderByDesc(QuestionKnowledge::getIsPrimary));
        return links.isEmpty() ? null : links.get(0).getKnowledgeId();
    }

    private List<QuestionBank> resolveBanks(Long userId, Long bankId) {
        if (bankId != null) {
            QuestionBank bank = bankMapper.selectById(bankId);
            if (bank == null) {
                throw BizException.notFound("题库");
            }
            if ("PRIVATE".equals(bank.getVisibility()) && !userId.equals(bank.getOwnerId())) {
                throw BizException.forbidden("无权使用该私人题库考试");
            }
            return List.of(bank);
        }
        return bankMapper.selectList(new LambdaQueryWrapper<QuestionBank>()
                .eq(QuestionBank::getStatus, 1)
                .and(w -> w.eq(QuestionBank::getVisibility, "PUBLIC").or().eq(QuestionBank::getOwnerId, userId)));
    }
}
