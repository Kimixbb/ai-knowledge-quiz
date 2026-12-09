package com.knowpoint.practice.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.knowpoint.analysis.service.MasteryService;
import com.knowpoint.bank.service.BankService;
import com.knowpoint.common.exception.BizException;
import com.knowpoint.common.security.UserContext;
import com.knowpoint.knowledge.entity.QuestionKnowledge;
import com.knowpoint.knowledge.mapper.QuestionKnowledgeMapper;
import com.knowpoint.practice.entity.AnswerRecord;
import com.knowpoint.practice.entity.FavoriteQuestion;
import com.knowpoint.practice.entity.WrongQuestion;
import com.knowpoint.practice.mapper.AnswerRecordMapper;
import com.knowpoint.practice.mapper.FavoriteQuestionMapper;
import com.knowpoint.practice.mapper.WrongQuestionMapper;
import com.knowpoint.question.entity.Question;
import com.knowpoint.question.mapper.QuestionMapper;
import com.knowpoint.question.service.QuestionService;
import com.knowpoint.question.vo.QuestionVO;
import com.knowpoint.recommendation.service.RecommendService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

@Service
@RequiredArgsConstructor
public class PracticeService {

    private final QuestionMapper questionMapper;
    private final AnswerRecordMapper answerMapper;
    private final WrongQuestionMapper wrongMapper;
    private final FavoriteQuestionMapper favoriteMapper;
    private final QuestionKnowledgeMapper qkMapper;
    private final QuestionService questionService;
    private final BankService bankService;
    private final MasteryService masteryService;
    private final RecommendService recommendService;
    private final PracticeSessionStore sessionStore;
    private final TransactionTemplate transactionTemplate;
    private final Object[] submitLocks = IntStream.range(0, 256)
            .mapToObj(index -> new Object()).toArray(Object[]::new);

    public record SessionVO(String sessionId, String mode, int total, QuestionVO first) {
    }

    public record SessionStateVO(String sessionId, String mode, int total, int currentIndex,
                                 List<SessionQuestionVO> questions) {
    }

    public record SessionQuestionVO(int index, Long questionId, boolean answered, QuestionVO question,
                                    String selectedAnswer, Boolean correct, String standardAnswer,
                                    Integer durationSeconds, LocalDateTime answeredAt) {
    }

    public record AnswerReq(String sessionId, Long questionId, String selectedAnswer,
                            Integer durationSeconds, String mode) {
    }

    public record AnswerResultVO(boolean correct, String standardAnswer, String selectedAnswer,
                                 QuestionVO question, Double masteryScore, String masteryStatus) {
    }

    @Transactional
    public SessionVO create(String mode, Long bankId, Long knowledgeId, Long questionId, Integer size, Long userId) {
        String m = mode == null ? "SEQUENTIAL" : mode.toUpperCase();
        int limit = size == null ? 20 : Math.max(1, Math.min(size, 100));
        List<Long> ids = switch (m) {
            case "SEQUENTIAL" -> bankQuestions(bankId, userId);
            case "RANDOM" -> {
                List<Long> all = new ArrayList<>(bankQuestions(bankId, userId));
                Collections.shuffle(all);
                yield all;
            }
            case "KNOWLEDGE" -> knowledgeQuestions(knowledgeId, userId);
            case "SINGLE" -> singleQuestion(questionId, userId);
            case "WRONG" -> wrongQuestions(userId);
            case "SMART" -> recommendService.generate(userId, limit).stream()
                    .map(RecommendService.RecVO::questionId).toList();
            default -> bankQuestions(bankId, userId);
        };
        ids = ids.stream().limit(limit).toList();
        if (ids.isEmpty()) {
            throw new BizException("该模式下暂时没有可用题目，请先导入题库或换个模式");
        }
        PracticeSessionStore.SessionState state = sessionStore.create(userId, m, bankId, knowledgeId, ids);
        QuestionVO first = ids.isEmpty() ? null : questionService.detail(ids.get(0), false, userId);
        return new SessionVO(state.getId(), m, ids.size(), first);
    }

    private List<Long> bankQuestions(Long bankId, Long userId) {
        if (bankId == null) {
            throw new BizException("顺序/随机练习需要指定题库");
        }
        bankService.requireReadable(bankId, userId);
        return questionMapper.selectList(new LambdaQueryWrapper<Question>()
                        .eq(Question::getBankId, bankId)
                        .eq(Question::getStatus, 1)
                        .orderByAsc(Question::getId))
                .stream().map(Question::getId).toList();
    }

    private List<Long> knowledgeQuestions(Long knowledgeId, Long userId) {
        if (knowledgeId == null) {
            throw new BizException("专项练习需要指定知识点");
        }
        return qkMapper.selectList(new LambdaQueryWrapper<QuestionKnowledge>()
                        .eq(QuestionKnowledge::getKnowledgeId, knowledgeId)).stream()
                .map(QuestionKnowledge::getQuestionId).distinct()
                .filter(questionId -> canReadQuestion(questionId, userId))
                .toList();
    }

    /**
     * 单题练习：从错题本/收藏点进来，直接练这一道。
     * 答完即结束，便于「错题重做」场景。
     */
    private List<Long> singleQuestion(Long questionId, Long userId) {
        if (questionId == null) {
            throw new BizException("单题练习需要指定题目");
        }
        Question q = questionMapper.selectById(questionId);
        if (q == null || (q.getStatus() != null && q.getStatus() == 0)) {
            throw new BizException("题目不存在或已下线");
        }
        bankService.requireReadable(q.getBankId(), userId);
        return List.of(questionId);
    }

    private List<Long> wrongQuestions(Long userId) {
        return wrongMapper.selectList(new LambdaQueryWrapper<WrongQuestion>()
                        .eq(WrongQuestion::getUserId, userId)
                        .eq(WrongQuestion::getIsMastered, 0)
                        .orderByDesc(WrongQuestion::getLastWrongAt))
                .stream().map(WrongQuestion::getQuestionId)
                .filter(questionId -> canReadQuestion(questionId, userId))
                .toList();
    }

    private boolean canReadQuestion(Long questionId, Long userId) {
        Question question = questionMapper.selectById(questionId);
        if (question == null || (question.getStatus() != null && question.getStatus() == 0)) {
            return false;
        }
        try {
            bankService.requireReadable(question.getBankId(), userId);
            return true;
        } catch (BizException error) {
            return false;
        }
    }

    public QuestionVO next(String sessionId, int index, Long userId) {
        PracticeSessionStore.SessionState state = requireSession(sessionId, userId);
        if (index < 0 || index >= state.getQuestionIds().size()) {
            return null;
        }
        return questionService.detail(state.getQuestionIds().get(index), false, userId);
    }

    private PracticeSessionStore.SessionState requireSession(String sessionId, Long userId) {
        if (sessionId == null || sessionId.isBlank()) {
            throw new BizException("练习会话不能为空");
        }
        PracticeSessionStore.SessionState state = sessionStore.get(sessionId);
        if (state == null || !state.getUserId().equals(userId)) {
            throw new BizException(404, "练习会话已过期，请重新开始");
        }
        return state;
    }

    public SessionStateVO sessionState(String sessionId, Long userId) {
        PracticeSessionStore.SessionState state = requireSession(sessionId, userId);
        Map<Long, AnswerRecord> answers = sessionAnswers(state, userId);
        List<SessionQuestionVO> questions = new ArrayList<>();
        int currentIndex = state.getQuestionIds().size();
        for (int i = 0; i < state.getQuestionIds().size(); i++) {
            Long questionId = state.getQuestionIds().get(i);
            AnswerRecord answer = answers.get(questionId);
            if (answer == null && currentIndex == state.getQuestionIds().size()) {
                currentIndex = i;
            }
            QuestionVO question = questionService.detail(questionId, answer != null, userId);
            if (answer == null) {
                questions.add(new SessionQuestionVO(i, questionId, false, question,
                        null, null, null, null, null));
            } else {
                question.setStandardAnswer(answer.getStandardAnswer());
                questions.add(new SessionQuestionVO(i, questionId, true, question,
                        answer.getSelectedAnswer(), answer.getIsCorrect() != null && answer.getIsCorrect() == 1,
                        answer.getStandardAnswer(), answer.getDurationSeconds(), answer.getAnsweredAt()));
            }
        }
        return new SessionStateVO(state.getId(), state.getMode(), state.getQuestionIds().size(),
                currentIndex, questions);
    }

    /**
     * 记录一次作答（判分 + 写答题流水 + 维护错题本）。
     * 考试场景会批量调用，用 recalcMastery=false 关闭逐题重算，最后统一重算。
     */
    @Transactional
    public boolean record(Long userId, Long questionId, String selectedAnswer, String sessionId,
                          String mode, Integer durationSeconds, boolean recalcMastery) {
        Question q = questionMapper.selectById(questionId);
        if (q == null) {
            throw BizException.notFound("题目");
        }
        String selected = selectedAnswer == null ? "" : selectedAnswer.trim().toUpperCase();
        boolean correct = selected.equalsIgnoreCase(q.getStandardAnswer());

        AnswerRecord record = new AnswerRecord();
        record.setUserId(userId);
        record.setQuestionId(q.getId());
        record.setSessionId(sessionId);
        record.setSelectedAnswer(selected);
        record.setStandardAnswer(q.getStandardAnswer());
        record.setIsCorrect(correct ? 1 : 0);
        record.setDurationSeconds(durationSeconds == null ? 0 : durationSeconds);
        record.setPracticeMode(mode == null ? "SEQUENTIAL" : mode.toUpperCase());
        record.setAnsweredAt(LocalDateTime.now());
        answerMapper.insert(record);

        updateWrongBook(userId, q.getId(), correct);
        if (recalcMastery) {
            masteryService.recalcByQuestion(userId, q.getId());
        }
        return correct;
    }

    public AnswerResultVO submit(AnswerReq req, Long userId) {
        PracticeSessionStore.SessionState state = requireSession(req.sessionId(), userId);
        if (!state.getQuestionIds().contains(req.questionId())) {
            throw new BizException("题目不属于当前练习会话");
        }
        AnswerReq answerReq = new AnswerReq(req.sessionId(), req.questionId(), req.selectedAnswer(),
                req.durationSeconds(), state.getMode());
        Object lock = submitLocks[Math.floorMod(req.sessionId().hashCode(), submitLocks.length)];
        synchronized (lock) {
            try {
                return transactionTemplate.execute(status -> doSubmit(answerReq, userId));
            } catch (DuplicateKeyException error) {
                return transactionTemplate.execute(status -> {
                    AnswerRecord first = firstAnswer(answerReq.sessionId(), answerReq.questionId(), userId);
                    if (first == null) {
                        throw error;
                    }
                    return answerResult(first, userId);
                });
            }
        }
    }

    private AnswerResultVO doSubmit(AnswerReq req, Long userId) {
        AnswerRecord answer = firstAnswer(req.sessionId(), req.questionId(), userId);
        if (answer == null) {
            record(userId, req.questionId(), req.selectedAnswer(), req.sessionId(),
                    req.mode(), req.durationSeconds(), true);
            answer = firstAnswer(req.sessionId(), req.questionId(), userId);
        }
        return answerResult(answer, userId);
    }

    private AnswerRecord firstAnswer(String sessionId, Long questionId, Long userId) {
        return answerMapper.selectOne(new LambdaQueryWrapper<AnswerRecord>()
                .eq(AnswerRecord::getSessionId, sessionId)
                .eq(AnswerRecord::getQuestionId, questionId)
                .eq(AnswerRecord::getUserId, userId)
                .orderByAsc(AnswerRecord::getId)
                .last("limit 1"));
    }

    private AnswerResultVO answerResult(AnswerRecord answer, Long userId) {
        Question q = questionMapper.selectById(answer.getQuestionId());
        if (q == null) {
            throw BizException.notFound("题目");
        }
        QuestionVO vo = questionService.detail(q.getId(), true, userId);
        vo.setStandardAnswer(answer.getStandardAnswer());
        Double score = null;
        String status = null;
        List<QuestionKnowledge> links = qkMapper.selectList(new LambdaQueryWrapper<QuestionKnowledge>()
                .eq(QuestionKnowledge::getQuestionId, q.getId())
                .eq(QuestionKnowledge::getIsPrimary, 1));
        if (!links.isEmpty()) {
            var uk = masteryService.find(userId, links.get(0).getKnowledgeId());
            if (uk != null) {
                score = uk.getMasteryScore() == null ? null : uk.getMasteryScore().doubleValue();
                status = uk.getMasteryStatus();
            }
        }
        return new AnswerResultVO(answer.getIsCorrect() != null && answer.getIsCorrect() == 1,
                answer.getStandardAnswer(), answer.getSelectedAnswer(), vo, score, status);
    }

    private void updateWrongBook(Long userId, Long questionId, boolean correct) {
        WrongQuestion w = wrongMapper.selectOne(new LambdaQueryWrapper<WrongQuestion>()
                .eq(WrongQuestion::getUserId, userId)
                .eq(WrongQuestion::getQuestionId, questionId));
        if (!correct) {
            if (w == null) {
                w = new WrongQuestion();
                w.setUserId(userId);
                w.setQuestionId(questionId);
                w.setWrongCount(1);
                w.setLastWrongAt(LocalDateTime.now());
                w.setIsMastered(0);
                wrongMapper.insert(w);
            } else {
                w.setWrongCount((w.getWrongCount() == null ? 0 : w.getWrongCount()) + 1);
                w.setLastWrongAt(LocalDateTime.now());
                w.setIsMastered(0);
                wrongMapper.updateById(w);
            }
            return;
        }
        if (w != null && (w.getIsMastered() == null || w.getIsMastered() == 0)) {
            List<AnswerRecord> last2 = answerMapper.selectList(new LambdaQueryWrapper<AnswerRecord>()
                    .eq(AnswerRecord::getUserId, userId)
                    .eq(AnswerRecord::getQuestionId, questionId)
                    .orderByDesc(AnswerRecord::getId)
                    .last("limit 2"));
            boolean allCorrect = last2.size() == 2 && last2.stream()
                    .allMatch(r -> r.getIsCorrect() != null && r.getIsCorrect() == 1);
            if (allCorrect) {
                w.setIsMastered(1);
                wrongMapper.updateById(w);
            }
        }
    }

    public Map<String, Object> summary(String sessionId, Long userId) {
        PracticeSessionStore.SessionState state = requireSession(sessionId, userId);
        Map<Long, AnswerRecord> answers = sessionAnswers(state, userId);
        int total = state.getQuestionIds().size();
        int correct = (int) answers.values().stream()
                .filter(answer -> answer.getIsCorrect() != null && answer.getIsCorrect() == 1)
                .count();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("sessionId", sessionId);
        m.put("total", total);
        m.put("answered", answers.size());
        m.put("unanswered", total - answers.size());
        m.put("correct", correct);
        m.put("accuracy", total == 0 ? 0 : Math.round(correct * 1000.0 / total) / 10.0);
        m.put("durationSeconds", answers.values().stream()
                .mapToInt(answer -> answer.getDurationSeconds() == null ? 0 : answer.getDurationSeconds()).sum());
        m.put("wrongQuestionIds", state.getQuestionIds().stream()
                .filter(questionId -> {
                    AnswerRecord answer = answers.get(questionId);
                    return answer != null && answer.getIsCorrect() != null && answer.getIsCorrect() == 0;
                })
                .toList());
        return m;
    }

    private Map<Long, AnswerRecord> sessionAnswers(PracticeSessionStore.SessionState state, Long userId) {
        List<AnswerRecord> records = answerMapper.selectList(new LambdaQueryWrapper<AnswerRecord>()
                .eq(AnswerRecord::getSessionId, state.getId())
                .eq(AnswerRecord::getUserId, userId)
                .orderByAsc(AnswerRecord::getId));
        Map<Long, AnswerRecord> answers = new LinkedHashMap<>();
        for (AnswerRecord answer : records) {
            if (state.getQuestionIds().contains(answer.getQuestionId())) {
                answers.putIfAbsent(answer.getQuestionId(), answer);
            }
        }
        return answers;
    }

    public List<Map<String, Object>> history(Long userId, int page, int size) {
        List<AnswerRecord> records = answerMapper.selectList(new LambdaQueryWrapper<AnswerRecord>()
                .eq(AnswerRecord::getUserId, userId)
                .orderByDesc(AnswerRecord::getId)
                .last("limit " + Math.max(1, Math.min(size, 100)) + " offset " + Math.max(0, (page - 1) * size)));
        List<Map<String, Object>> list = new ArrayList<>();
        for (AnswerRecord r : records) {
            Question q = questionMapper.selectById(r.getQuestionId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.getId());
            m.put("questionId", r.getQuestionId());
            m.put("content", q == null ? "题目已删除" : q.getContent());
            m.put("selectedAnswer", r.getSelectedAnswer());
            m.put("standardAnswer", r.getStandardAnswer());
            m.put("correct", r.getIsCorrect() != null && r.getIsCorrect() == 1);
            m.put("answeredAt", r.getAnsweredAt());
            list.add(m);
        }
        return list;
    }

    public List<Map<String, Object>> wrongList(Long userId, Long knowledgeId, int page, int size) {
        List<WrongQuestion> rows = wrongMapper.selectList(new LambdaQueryWrapper<WrongQuestion>()
                .eq(WrongQuestion::getUserId, userId)
                .eq(WrongQuestion::getIsMastered, 0)
                .orderByDesc(WrongQuestion::getLastWrongAt));
        List<Map<String, Object>> list = new ArrayList<>();
        for (WrongQuestion w : rows) {
            if (knowledgeId != null) {
                Long cnt = qkMapper.selectCount(new LambdaQueryWrapper<QuestionKnowledge>()
                        .eq(QuestionKnowledge::getQuestionId, w.getQuestionId())
                        .eq(QuestionKnowledge::getKnowledgeId, knowledgeId));
                if (cnt == null || cnt == 0) {
                    continue;
                }
            }
            Question q = questionMapper.selectById(w.getQuestionId());
            if (q == null) {
                continue;
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", w.getId());
            m.put("questionId", w.getQuestionId());
            m.put("content", q.getContent());
            m.put("wrongCount", w.getWrongCount());
            m.put("lastWrongAt", w.getLastWrongAt());
            list.add(m);
        }
        int from = Math.min(list.size(), Math.max(0, (page - 1) * size));
        int to = Math.min(list.size(), from + size);
        return list.subList(from, to);
    }

    @Transactional
    public void masterWrong(Long userId, Long wrongId) {
        WrongQuestion w = wrongMapper.selectById(wrongId);
        if (w == null || !userId.equals(w.getUserId())) {
            throw BizException.notFound("错题记录");
        }
        w.setIsMastered(1);
        wrongMapper.updateById(w);
    }

    @Transactional
    public void removeWrong(Long userId, Long questionId) {
        wrongMapper.delete(new LambdaQueryWrapper<WrongQuestion>()
                .eq(WrongQuestion::getUserId, userId)
                .eq(WrongQuestion::getQuestionId, questionId));
    }

    public List<Map<String, Object>> favoriteList(Long userId) {
        List<FavoriteQuestion> rows = favoriteMapper.selectList(new LambdaQueryWrapper<FavoriteQuestion>()
                .eq(FavoriteQuestion::getUserId, userId)
                .orderByDesc(FavoriteQuestion::getId));
        List<Map<String, Object>> list = new ArrayList<>();
        for (FavoriteQuestion f : rows) {
            Question q = questionMapper.selectById(f.getQuestionId());
            if (q == null) {
                continue;
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", f.getId());
            m.put("questionId", f.getQuestionId());
            m.put("content", q.getContent());
            m.put("bankId", q.getBankId());
            m.put("createdAt", f.getCreatedAt());
            list.add(m);
        }
        return list;
    }

    @Transactional
    public void favorite(Long userId, Long questionId, boolean add) {
        if (add) {
            Long exists = favoriteMapper.selectCount(new LambdaQueryWrapper<FavoriteQuestion>()
                    .eq(FavoriteQuestion::getUserId, userId)
                    .eq(FavoriteQuestion::getQuestionId, questionId));
            if (exists != null && exists > 0) {
                return;
            }
            FavoriteQuestion f = new FavoriteQuestion();
            f.setUserId(userId);
            f.setQuestionId(questionId);
            f.setCreatedAt(LocalDateTime.now());
            favoriteMapper.insert(f);
        } else {
            favoriteMapper.delete(new LambdaQueryWrapper<FavoriteQuestion>()
                    .eq(FavoriteQuestion::getUserId, userId)
                    .eq(FavoriteQuestion::getQuestionId, questionId));
        }
    }

    public boolean isFavorite(Long userId, Long questionId) {
        Long cnt = favoriteMapper.selectCount(new LambdaQueryWrapper<FavoriteQuestion>()
                .eq(FavoriteQuestion::getUserId, userId)
                .eq(FavoriteQuestion::getQuestionId, questionId));
        return cnt != null && cnt > 0;
    }
}
