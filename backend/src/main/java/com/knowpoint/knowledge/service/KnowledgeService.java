package com.knowpoint.knowledge.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.knowpoint.ai.AiService;
import com.knowpoint.bank.entity.QuestionBank;
import com.knowpoint.bank.mapper.QuestionBankMapper;
import com.knowpoint.bank.service.BankService;
import com.knowpoint.common.exception.BizException;
import com.knowpoint.common.security.UserContext;
import com.knowpoint.knowledge.entity.KnowledgePoint;
import com.knowpoint.knowledge.entity.QuestionKnowledge;
import com.knowpoint.knowledge.mapper.KnowledgePointMapper;
import com.knowpoint.knowledge.mapper.QuestionKnowledgeMapper;
import com.knowpoint.question.entity.Question;
import com.knowpoint.question.mapper.QuestionMapper;
import com.knowpoint.question.service.QuestionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class KnowledgeService {

    private final KnowledgePointMapper kpMapper;
    private final QuestionKnowledgeMapper qkMapper;
    private final QuestionMapper questionMapper;
    private final QuestionBankMapper bankMapper;
    private final BankService bankService;
    private final QuestionService questionService;
    private final AiService aiService;
    private final com.knowpoint.analysis.mapper.UserKnowledgeMapper userKnowledgeMapper;

    public record KpNode(Long id, String name, String description, Integer level, Integer examWeight,
                         Long questionCount, Double masteryScore, String masteryStatus,
                         List<KpNode> children) {
    }

    public record ClassifyVO(Long questionId, Long primaryKpId, String primaryKpName,
                             List<String> secondaryKps, double confidence, String reason) {
    }

    public List<KpNode> tree(Long subjectId, Long userId) {
        List<KnowledgePoint> all = kpMapper.selectList(new LambdaQueryWrapper<KnowledgePoint>()
                .eq(KnowledgePoint::getStatus, 1)
                .eq(subjectId != null, KnowledgePoint::getSubjectId, subjectId)
                .orderByAsc(KnowledgePoint::getLevel).orderByAsc(KnowledgePoint::getId));

        Map<Long, Long> countMap = new HashMap<>();
        Map<Long, Question> questionCache = new HashMap<>();
        for (QuestionKnowledge qk : qkMapper.selectList(null)) {
            Question q = questionCache.computeIfAbsent(qk.getQuestionId(), questionMapper::selectById);
            if (q != null && bankService.canRead(q.getBankId(), userId)) {
                countMap.merge(qk.getKnowledgeId(), 1L, Long::sum);
            }
        }
        Map<Long, Double> masteryMap = new HashMap<>();
        Map<Long, String> statusMap = new HashMap<>();
        if (userId != null) {
            for (var uk : masteryAll(userId)) {
                masteryMap.put(uk.knowledgeId(), uk.score());
                statusMap.put(uk.knowledgeId(), uk.status());
            }
        }

        Map<Long, List<KnowledgePoint>> byParent = new HashMap<>();
        List<KnowledgePoint> roots = new ArrayList<>();
        for (KnowledgePoint kp : all) {
            if (kp.getParentId() == null) {
                roots.add(kp);
            } else {
                byParent.computeIfAbsent(kp.getParentId(), k -> new ArrayList<>()).add(kp);
            }
        }

        return roots.stream()
                .map(r -> buildNode(r, byParent, countMap, masteryMap, statusMap))
                .toList();
    }

    private KpNode buildNode(KnowledgePoint kp, Map<Long, List<KnowledgePoint>> byParent,
                             Map<Long, Long> countMap, Map<Long, Double> masteryMap,
                             Map<Long, String> statusMap) {
        List<KpNode> children = byParent.getOrDefault(kp.getId(), List.of()).stream()
                .sorted(Comparator.comparing(KnowledgePoint::getId))
                .map(c -> buildNode(c, byParent, countMap, masteryMap, statusMap))
                .toList();
        long self = countMap.getOrDefault(kp.getId(), 0L) + children.stream()
                .mapToLong(KpNode::questionCount).sum();
        return new KpNode(kp.getId(), kp.getName(), kp.getDescription(), kp.getLevel(),
                kp.getExamWeight(), self, masteryMap.get(kp.getId()), statusMap.get(kp.getId()), children);
    }

    public record MasteryRow(Long knowledgeId, Double score, String status) {
    }

    private List<MasteryRow> masteryAll(Long userId) {
        return userKnowledgeMapper.selectList(new LambdaQueryWrapper<com.knowpoint.analysis.entity.UserKnowledge>()
                        .eq(com.knowpoint.analysis.entity.UserKnowledge::getUserId, userId)).stream()
                .map(uk -> new MasteryRow(uk.getKnowledgeId(),
                        uk.getMasteryScore() == null ? 0 : uk.getMasteryScore().doubleValue(),
                        uk.getMasteryStatus()))
                .toList();
    }

    public Map<String, Object> detail(Long kpId, Long userId) {
        KnowledgePoint kp = kpMapper.selectById(kpId);
        if (kp == null) {
            throw BizException.notFound("知识点");
        }
        Map<String, Object> map = new HashMap<>();
        map.put("id", kp.getId());
        map.put("name", kp.getName());
        map.put("description", kp.getDescription());
        map.put("level", kp.getLevel());
        map.put("examWeight", kp.getExamWeight());
        map.put("questionCount", questionIdsOf(kpId, userId).size());
        List<KnowledgePoint> siblings = kpMapper.selectList(new LambdaQueryWrapper<KnowledgePoint>()
                .eq(KnowledgePoint::getSubjectId, kp.getSubjectId())
                .ne(KnowledgePoint::getId, kpId));
        map.put("related", siblings.stream()
                .filter(s -> s.getParentId() != null && s.getParentId().equals(kp.getParentId()))
                .map(KnowledgePoint::getName).toList());
        return map;
    }

    public List<Long> questionIdsOf(Long kpId, Long userId) {
        List<Long> ids = qkMapper.selectList(new LambdaQueryWrapper<QuestionKnowledge>()
                        .eq(QuestionKnowledge::getKnowledgeId, kpId)).stream()
                .map(QuestionKnowledge::getQuestionId).distinct().toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        return questionMapper.selectBatchIds(ids).stream()
                .filter(q -> q.getStatus() != null && q.getStatus() == 1)
                .filter(q -> bankService.canRead(q.getBankId(), userId))
                .map(Question::getId)
                .distinct()
                .toList();
    }

    @Transactional
    public ClassifyVO classify(Long questionId, Long userId) {
        Question q = questionMapper.selectById(questionId);
        if (q == null) {
            throw BizException.notFound("题目");
        }
        QuestionBank bank = bankMapper.selectById(q.getBankId());
        Long subjectId = bank == null ? null : bank.getSubjectId();
        List<KnowledgePoint> candidates = kpMapper.selectList(new LambdaQueryWrapper<KnowledgePoint>()
                .eq(KnowledgePoint::getStatus, 1)
                .eq(subjectId != null, KnowledgePoint::getSubjectId, subjectId)
                .orderByDesc(KnowledgePoint::getExamWeight));

        List<AiService.Kp> kpCandidates = candidates.stream()
                .map(k -> new AiService.Kp(k.getName(), k.getDescription())).toList();

        AiService.ClassifyResult result = aiService.classify(new AiService.ClassifyInput(
                subjectId == null ? "通用" : "学科#" + subjectId,
                q.getContent(), questionService.aiOptions(questionId), q.getStandardAnswer(), kpCandidates));

        KnowledgePoint primary = resolveKp(result.primaryKp(), subjectId, candidates);
        List<String> secondaryNames = new ArrayList<>();
        qkMapper.delete(new LambdaQueryWrapper<QuestionKnowledge>()
                .eq(QuestionKnowledge::getQuestionId, questionId));

        QuestionKnowledge primaryLink = new QuestionKnowledge();
        primaryLink.setQuestionId(questionId);
        primaryLink.setKnowledgeId(primary.getId());
        primaryLink.setConfidence(BigDecimal.valueOf(result.confidence()));
        primaryLink.setIsPrimary(1);
        qkMapper.insert(primaryLink);

        for (String name : result.secondaryKps()) {
            if (name == null || name.isBlank() || name.equals(primary.getName())) {
                continue;
            }
            KnowledgePoint secondary = resolveKp(name, subjectId, candidates);
            if (secondary.getId().equals(primary.getId())) {
                continue;
            }
            QuestionKnowledge link = new QuestionKnowledge();
            link.setQuestionId(questionId);
            link.setKnowledgeId(secondary.getId());
            link.setConfidence(BigDecimal.valueOf(Math.max(0.3, result.confidence() - 0.2)));
            link.setIsPrimary(0);
            qkMapper.insert(link);
            secondaryNames.add(secondary.getName());
        }

        return new ClassifyVO(questionId, primary.getId(), primary.getName(), secondaryNames,
                result.confidence(), result.reason());
    }

    /**
     * 人工校正题目所属知识点：仅题库 owner/admin 可操作。
     */
    @Transactional
    public ClassifyVO assignKnowledge(Long questionId, Long primaryKpId, List<Long> secondaryKpIds, Long userId) {
        Question q = questionMapper.selectById(questionId);
        if (q == null) {
            throw BizException.notFound("题目");
        }
        QuestionBank bank = bankService.requireOwned(q.getBankId());

        KnowledgePoint primary = kpMapper.selectById(primaryKpId);
        if (primary == null || primary.getStatus() == null || primary.getStatus() != 1) {
            throw BizException.notFound("主知识点");
        }
        if (bank.getSubjectId() != null && primary.getSubjectId() != null
                && !bank.getSubjectId().equals(primary.getSubjectId())) {
            throw new BizException("主知识点不属于该题库学科");
        }

        List<KnowledgePoint> secondary = new ArrayList<>();
        if (secondaryKpIds != null) {
            for (Long id : secondaryKpIds) {
                if (id == null || id.equals(primaryKpId)) {
                    continue;
                }
                if (secondary.stream().anyMatch(kp -> kp.getId().equals(id))) {
                    continue;
                }
                KnowledgePoint kp = kpMapper.selectById(id);
                if (kp == null || kp.getStatus() == null || kp.getStatus() != 1) {
                    throw BizException.notFound("次知识点");
                }
                if (bank.getSubjectId() != null && kp.getSubjectId() != null
                        && !bank.getSubjectId().equals(kp.getSubjectId())) {
                    throw new BizException("次知识点不属于该题库学科");
                }
                secondary.add(kp);
            }
        }

        qkMapper.delete(new LambdaQueryWrapper<QuestionKnowledge>()
                .eq(QuestionKnowledge::getQuestionId, questionId));

        QuestionKnowledge primaryLink = new QuestionKnowledge();
        primaryLink.setQuestionId(questionId);
        primaryLink.setKnowledgeId(primary.getId());
        primaryLink.setConfidence(BigDecimal.ONE);
        primaryLink.setIsPrimary(1);
        qkMapper.insert(primaryLink);

        List<String> secondaryNames = new ArrayList<>();
        for (KnowledgePoint kp : secondary) {
            QuestionKnowledge link = new QuestionKnowledge();
            link.setQuestionId(questionId);
            link.setKnowledgeId(kp.getId());
            link.setConfidence(BigDecimal.ONE);
            link.setIsPrimary(0);
            qkMapper.insert(link);
            secondaryNames.add(kp.getName());
        }

        return new ClassifyVO(questionId, primary.getId(), primary.getName(), secondaryNames,
                1.0, "人工校正");
    }

    private KnowledgePoint resolveKp(String name, Long subjectId, List<KnowledgePoint> candidates) {
        if (name == null || name.isBlank()) {
            throw new BizException("AI 未返回有效知识点");
        }
        String trimmed = name.trim();
        for (KnowledgePoint kp : candidates) {
            if (kp.getName().equalsIgnoreCase(trimmed)) {
                return kp;
            }
        }
        KnowledgePoint kp = new KnowledgePoint();
        kp.setSubjectId(subjectId);
        kp.setParentId(null);
        kp.setName(trimmed);
        kp.setDescription("由 AI 归类时自动创建，建议人工补充说明");
        kp.setLevel(1);
        kp.setSourceType("AI");
        kp.setExamWeight(3);
        kp.setStatus(1);
        kp.setCreatedAt(LocalDateTime.now());
        kpMapper.insert(kp);
        candidates.add(kp);
        return kp;
    }

    @Transactional
    public KnowledgePoint create(String name, Long subjectId, Long parentId, String description, Integer weight) {
        if (!"ADMIN".equals(UserContext.role())) {
            throw BizException.forbidden("只有管理员可以维护公共知识体系");
        }
        KnowledgePoint kp = new KnowledgePoint();
        kp.setName(name);
        kp.setSubjectId(subjectId);
        kp.setParentId(parentId);
        kp.setDescription(description);
        kp.setLevel(parentId == null ? 1 : 2);
        kp.setSourceType("MANUAL");
        kp.setExamWeight(weight == null ? 3 : weight);
        kp.setStatus(1);
        kp.setCreatedAt(LocalDateTime.now());
        kpMapper.insert(kp);
        return kp;
    }

    @Transactional
    public KnowledgePoint update(Long id, String name, String description, Integer weight) {
        KnowledgePoint kp = kpMapper.selectById(id);
        if (kp == null) {
            throw BizException.notFound("知识点");
        }
        if (!"ADMIN".equals(UserContext.role())) {
            throw BizException.forbidden("只有管理员可以维护公共知识体系");
        }
        if (name != null) {
            kp.setName(name);
        }
        if (description != null) {
            kp.setDescription(description);
        }
        if (weight != null) {
            kp.setExamWeight(weight);
        }
        kpMapper.updateById(kp);
        return kp;
    }

    public List<Map<String, Object>> coverage(Long bankId, Long userId) {
        bankService.requireReadable(bankId, userId);
        List<Question> questions = questionMapper.selectList(new LambdaQueryWrapper<Question>()
                .eq(Question::getBankId, bankId));
        Map<Long, Long> counter = new HashMap<>();
        if (!questions.isEmpty()) {
            List<Long> ids = questions.stream().map(Question::getId).toList();
            for (QuestionKnowledge qk : qkMapper.selectList(new LambdaQueryWrapper<QuestionKnowledge>()
                    .in(QuestionKnowledge::getQuestionId, ids))) {
                counter.merge(qk.getKnowledgeId(), 1L, Long::sum);
            }
        }
        return counter.entrySet().stream()
                .map(e -> {
                    KnowledgePoint kp = kpMapper.selectById(e.getKey());
                    Map<String, Object> m = new HashMap<>();
                    m.put("knowledgeId", e.getKey());
                    m.put("name", kp == null ? "已删除" : kp.getName());
                    m.put("count", e.getValue());
                    return m;
                })
                .sorted((a, b) -> Long.compare((Long) b.get("count"), (Long) a.get("count")))
                .collect(Collectors.toList());
    }
}
