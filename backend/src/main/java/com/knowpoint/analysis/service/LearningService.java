package com.knowpoint.analysis.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.knowpoint.analysis.entity.StudyPlan;
import com.knowpoint.analysis.entity.UserKnowledge;
import com.knowpoint.analysis.mapper.StudyPlanMapper;
import com.knowpoint.analysis.mapper.UserKnowledgeMapper;
import com.knowpoint.practice.entity.AnswerRecord;
import com.knowpoint.practice.entity.WrongQuestion;
import com.knowpoint.practice.mapper.AnswerRecordMapper;
import com.knowpoint.practice.mapper.WrongQuestionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
@RequiredArgsConstructor
public class LearningService {

    private final AnswerRecordMapper answerMapper;
    private final WrongQuestionMapper wrongMapper;
    private final UserKnowledgeMapper ukMapper;
    private final StudyPlanMapper planMapper;
    private final MasteryService masteryService;

    public Map<String, Object> overview(Long userId) {
        LocalDateTime todayStart = LocalDate.now().atStartOfDay();
        Long total = answerMapper.selectCount(new LambdaQueryWrapper<AnswerRecord>()
                .eq(AnswerRecord::getUserId, userId));
        Long today = answerMapper.selectCount(new LambdaQueryWrapper<AnswerRecord>()
                .eq(AnswerRecord::getUserId, userId)
                .ge(AnswerRecord::getAnsweredAt, todayStart));
        Long correct = answerMapper.selectCount(new LambdaQueryWrapper<AnswerRecord>()
                .eq(AnswerRecord::getUserId, userId)
                .eq(AnswerRecord::getIsCorrect, 1));
        Long wrongCount = wrongMapper.selectCount(new LambdaQueryWrapper<WrongQuestion>()
                .eq(WrongQuestion::getUserId, userId)
                .eq(WrongQuestion::getIsMastered, 0));
        Long mastered = ukMapper.selectCount(new LambdaQueryWrapper<UserKnowledge>()
                .eq(UserKnowledge::getUserId, userId)
                .eq(UserKnowledge::getMasteryStatus, "MASTERED"));
        Long weak = ukMapper.selectCount(new LambdaQueryWrapper<UserKnowledge>()
                .eq(UserKnowledge::getUserId, userId)
                .eq(UserKnowledge::getMasteryStatus, "WEAK"));

        long totalN = total == null ? 0 : total;
        long correctN = correct == null ? 0 : correct;
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("totalAnswered", totalN);
        map.put("todayAnswered", today == null ? 0 : today);
        map.put("correctRate", totalN == 0 ? 0 : Math.round(correctN * 1000.0 / totalN) / 10.0);
        map.put("masteredCount", mastered == null ? 0 : mastered);
        map.put("weakCount", weak == null ? 0 : weak);
        map.put("wrongCount", wrongCount == null ? 0 : wrongCount);
        map.put("streakDays", streak(userId));
        return map;
    }

    public int streak(Long userId) {
        List<AnswerRecord> records = answerMapper.selectList(new LambdaQueryWrapper<AnswerRecord>()
                .eq(AnswerRecord::getUserId, userId)
                .orderByDesc(AnswerRecord::getAnsweredAt)
                .last("limit 500"));
        if (records.isEmpty()) {
            return 0;
        }
        List<LocalDate> dates = records.stream()
                .map(r -> r.getAnsweredAt() == null ? null : r.getAnsweredAt().toLocalDate())
                .filter(d -> d != null)
                .distinct()
                .sorted(Comparator.reverseOrder())
                .toList();
        LocalDate today = LocalDate.now();
        LocalDate cursor = dates.get(0);
        if (!cursor.equals(today) && !cursor.equals(today.minusDays(1))) {
            return 0;
        }
        int streak = 1;
        for (int i = 1; i < dates.size(); i++) {
            if (dates.get(i).equals(cursor.minusDays(1))) {
                streak++;
                cursor = dates.get(i);
            } else {
                break;
            }
        }
        return streak;
    }

    public List<Map<String, Object>> trend(Long userId, int days) {
        int d = Math.max(1, Math.min(days, 90));
        LocalDate from = LocalDate.now().minusDays(d - 1);
        List<AnswerRecord> records = answerMapper.selectList(new LambdaQueryWrapper<AnswerRecord>()
                .eq(AnswerRecord::getUserId, userId)
                .ge(AnswerRecord::getAnsweredAt, from.atStartOfDay()));

        Map<LocalDate, int[]> counter = new TreeMap<>();
        for (int i = 0; i < d; i++) {
            counter.put(from.plusDays(i), new int[]{0, 0});
        }
        for (AnswerRecord r : records) {
            if (r.getAnsweredAt() == null) {
                continue;
            }
            int[] arr = counter.get(r.getAnsweredAt().toLocalDate());
            if (arr == null) {
                continue;
            }
            arr[0]++;
            if (r.getIsCorrect() != null && r.getIsCorrect() == 1) {
                arr[1]++;
            }
        }
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("MM-dd");
        List<Map<String, Object>> list = new ArrayList<>();
        counter.forEach((date, arr) -> {
            Map<String, Object> m = new HashMap<>();
            m.put("date", date.format(fmt));
            m.put("answered", arr[0]);
            m.put("correctRate", arr[0] == 0 ? 0 : Math.round(arr[1] * 1000.0 / arr[0]) / 10.0);
            list.add(m);
        });
        return list;
    }

    public Map<String, Object> plan(Long userId) {
        LocalDate today = LocalDate.now();
        StudyPlan plan = planMapper.selectOne(new LambdaQueryWrapper<StudyPlan>()
                .eq(StudyPlan::getUserId, userId)
                .eq(StudyPlan::getPlanDate, today));
        if (plan == null) {
            plan = new StudyPlan();
            plan.setUserId(userId);
            plan.setPlanDate(today);
            plan.setTargetCount(20);
            plan.setFinishedCount(0);
            plan.setCreatedAt(LocalDateTime.now());
            planMapper.insert(plan);
        }
        Long todayAnswered = answerMapper.selectCount(new LambdaQueryWrapper<AnswerRecord>()
                .eq(AnswerRecord::getUserId, userId)
                .ge(AnswerRecord::getAnsweredAt, today.atStartOfDay()));
        int finished = todayAnswered == null ? 0 : todayAnswered.intValue();
        int target = plan.getTargetCount() == null ? 20 : plan.getTargetCount();

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("date", today.toString());
        m.put("targetCount", target);
        m.put("finishedCount", finished);
        m.put("percent", target <= 0 ? 0 : Math.min(100, Math.round(finished * 1000.0 / target) / 10.0));
        return m;
    }

    @Transactional
    public Map<String, Object> updatePlan(Long userId, Integer targetCount) {
        int target = targetCount == null ? 20 : Math.max(1, Math.min(200, targetCount));
        LocalDate today = LocalDate.now();
        StudyPlan plan = planMapper.selectOne(new LambdaQueryWrapper<StudyPlan>()
                .eq(StudyPlan::getUserId, userId)
                .eq(StudyPlan::getPlanDate, today));
        if (plan == null) {
            plan = new StudyPlan();
            plan.setUserId(userId);
            plan.setPlanDate(today);
            plan.setTargetCount(target);
            plan.setFinishedCount(0);
            plan.setCreatedAt(LocalDateTime.now());
            planMapper.insert(plan);
        } else {
            plan.setTargetCount(target);
            planMapper.updateById(plan);
        }
        return plan(userId);
    }

    public Map<String, Object> report(Long userId) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("overview", overview(userId));
        map.put("trend", trend(userId, 7));
        map.put("mastery", masteryService.list(userId));
        return map;
    }
}
