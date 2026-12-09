package com.knowpoint.question.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowpoint.ai.AiService;
import com.knowpoint.bank.entity.QuestionBank;
import com.knowpoint.bank.mapper.QuestionBankMapper;
import com.knowpoint.bank.service.BankService;
import com.knowpoint.common.exception.BizException;
import com.knowpoint.common.result.PageResult;
import com.knowpoint.common.security.UserContext;
import com.knowpoint.knowledge.entity.KnowledgePoint;
import com.knowpoint.knowledge.entity.QuestionAnalysis;
import com.knowpoint.knowledge.entity.QuestionKnowledge;
import com.knowpoint.knowledge.mapper.KnowledgePointMapper;
import com.knowpoint.knowledge.mapper.QuestionAnalysisMapper;
import com.knowpoint.knowledge.mapper.QuestionKnowledgeMapper;
import com.knowpoint.practice.entity.AnswerRecord;
import com.knowpoint.practice.entity.FavoriteQuestion;
import com.knowpoint.practice.mapper.AnswerRecordMapper;
import com.knowpoint.practice.mapper.FavoriteQuestionMapper;
import com.knowpoint.question.dto.QuestionCreateReq;
import com.knowpoint.question.entity.Question;
import com.knowpoint.question.entity.QuestionOption;
import com.knowpoint.question.mapper.QuestionMapper;
import com.knowpoint.question.mapper.QuestionOptionMapper;
import com.knowpoint.question.vo.QuestionVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class QuestionService {

    private final QuestionMapper questionMapper;
    private final QuestionOptionMapper optionMapper;
    private final QuestionKnowledgeMapper qkMapper;
    private final KnowledgePointMapper kpMapper;
    private final QuestionAnalysisMapper analysisMapper;
    private final FavoriteQuestionMapper favoriteMapper;
    private final AnswerRecordMapper answerMapper;
    private final QuestionBankMapper bankMapper;
    private final BankService bankService;
    private final AiService aiService;
    private final ObjectMapper objectMapper;

    public PageResult<QuestionVO> pageByBank(Long bankId, int page, int size, Long userId) {
        bankService.requireReadable(bankId, userId);
        Page<Question> p = questionMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<Question>().eq(Question::getBankId, bankId)
                        .eq(Question::getStatus, 1).orderByAsc(Question::getId));
        List<QuestionVO> vos = p.getRecords().stream().map(q -> toVO(q, false, userId)).toList();
        return PageResult.of(vos, p.getTotal(), p.getCurrent(), p.getSize());
    }

    public QuestionVO detail(Long id, boolean withAnswer, Long userId) {
        Question q = requireQuestion(id);
        if (userId != null) {
            bankService.requireReadable(q.getBankId(), userId);
        }
        return toVO(q, withAnswer, userId);
    }

    public QuestionVO userDetail(Long id, Long userId) {
        Question q = requireQuestion(id);
        bankService.requireReadable(q.getBankId(), userId);
        return toVO(q, true, userId);
    }

    public boolean canViewAnswer(Long id, Long userId) {
        Question q = requireQuestion(id);
        bankService.requireReadable(q.getBankId(), userId);
        return canViewAnswer(q, userId);
    }

    public void requireAnalysisAccess(Long id, Long userId) {
        Question q = requireQuestion(id);
        bankService.requireReadable(q.getBankId(), userId);
    }

    private Question requireQuestion(Long id) {
        Question q = questionMapper.selectById(id);
        if (q == null) {
            throw BizException.notFound("题目");
        }
        return q;
    }

    private boolean canViewAnswer(Question q, Long userId) {
        if (canManage(q, userId)) {
            return true;
        }
        Long answered = answerMapper.selectCount(new LambdaQueryWrapper<AnswerRecord>()
                .eq(AnswerRecord::getUserId, userId)
                .eq(AnswerRecord::getQuestionId, q.getId()));
        return answered != null && answered > 0;
    }

    private boolean canManage(Question q, Long userId) {
        if ("ADMIN".equals(UserContext.role())) {
            return true;
        }
        QuestionBank bank = bankMapper.selectById(q.getBankId());
        return bank != null && userId.equals(bank.getOwnerId());
    }

    @Transactional
    public QuestionVO create(QuestionCreateReq req, Long userId) {
        QuestionBank bank = bankMapper.selectById(req.bankId());
        if (bank == null) {
            throw BizException.notFound("题库");
        }
        boolean admin = "ADMIN".equals(UserContext.role());
        if ("PUBLIC".equals(bank.getVisibility()) && !admin) {
            throw BizException.forbidden("公共题库只能由管理员维护");
        }
        if (!admin && !userId.equals(bank.getOwnerId())) {
            throw BizException.forbidden("无权向该题库添加题目");
        }
        String answer = req.answer().trim().toUpperCase();
        boolean keyExists = req.options().stream().anyMatch(o -> o.key().equalsIgnoreCase(answer));
        if (!keyExists) {
            throw new BizException("标准答案必须对应某个选项");
        }

        Question q = new Question();
        q.setBankId(req.bankId());
        q.setContent(req.content().trim());
        q.setQuestionType("SINGLE_CHOICE");
        q.setStandardAnswer(answer);
        q.setDifficulty(req.difficulty() == null ? 3 : req.difficulty());
        q.setSource(req.source());
        q.setCreatorId(userId);
        q.setStatus(1);
        q.setCreatedAt(LocalDateTime.now());
        q.setUpdatedAt(LocalDateTime.now());
        q.setDeleted(0);
        questionMapper.insert(q);

        int order = 0;
        for (QuestionCreateReq.OptionReq o : req.options()) {
            QuestionOption option = new QuestionOption();
            option.setQuestionId(q.getId());
            option.setOptionKey(o.key().toUpperCase());
            option.setOptionContent(o.content());
            option.setSortOrder(order++);
            optionMapper.insert(option);
        }
        touchBank(req.bankId());
        return toVO(q, false, userId);
    }

    @Transactional
    public QuestionVO update(Long id, QuestionCreateReq req, Long userId) {
        Question q = questionMapper.selectById(id);
        if (q == null) {
            throw BizException.notFound("题目");
        }
        requireManage(q, userId);
        String answer = req.answer().trim().toUpperCase();
        boolean keyExists = req.options().stream().anyMatch(o -> o.key().equalsIgnoreCase(answer));
        if (!keyExists) {
            throw new BizException("标准答案必须对应某个选项");
        }
        q.setContent(req.content());
        q.setStandardAnswer(answer);
        q.setDifficulty(req.difficulty() == null ? q.getDifficulty() : req.difficulty());
        q.setSource(req.source());
        q.setUpdatedAt(LocalDateTime.now());
        questionMapper.updateById(q);

        optionMapper.delete(new LambdaQueryWrapper<QuestionOption>().eq(QuestionOption::getQuestionId, id));
        int order = 0;
        for (QuestionCreateReq.OptionReq o : req.options()) {
            QuestionOption option = new QuestionOption();
            option.setQuestionId(id);
            option.setOptionKey(o.key().toUpperCase());
            option.setOptionContent(o.content());
            option.setSortOrder(order++);
            optionMapper.insert(option);
        }
        return toVO(q, false, userId);
    }

    @Transactional
    public void delete(Long id, Long userId) {
        Question q = questionMapper.selectById(id);
        if (q == null) {
            return;
        }
        requireManage(q, userId);
        questionMapper.deleteById(id);
        touchBank(q.getBankId());
    }

    private void requireManage(Question q, Long userId) {
        if (!canManage(q, userId)) {
            throw BizException.forbidden("无权修改该题目");
        }
    }

    @Transactional
    public QuestionVO analyze(Long questionId, Long userId) {
        requireAnalysisAccess(questionId, userId);
        Question q = requireQuestion(questionId);
        List<QuestionOption> options = listOptions(questionId);
        List<AiService.Option> aiOptions = options.stream()
                .map(o -> new AiService.Option(o.getOptionKey(), o.getOptionContent())).toList();

        AiService.ExplainResult result = aiService.explain(
                new AiService.ExplainInput(q.getContent(), aiOptions, q.getStandardAnswer()));

        QuestionAnalysis existing = analysisMapper.selectOne(new LambdaQueryWrapper<QuestionAnalysis>()
                .eq(QuestionAnalysis::getQuestionId, questionId)
                .orderByDesc(QuestionAnalysis::getVersion).last("limit 1"));

        QuestionAnalysis entity = new QuestionAnalysis();
        entity.setQuestionId(questionId);
        entity.setCorrectExplanation(result.correctExplanation());
        try {
            entity.setOptionAnalysis(objectMapper.writeValueAsString(result.optionAnalysis()));
        } catch (Exception e) {
            entity.setOptionAnalysis("{}");
        }
        entity.setMemoryTips(result.memoryTips());
        entity.setModelName("ai");
        entity.setVersion(existing == null ? 1 : existing.getVersion() + 1);
        entity.setCreatedAt(LocalDateTime.now());
        analysisMapper.insert(entity);

        return toVO(q, true, userId);
    }

    public QuestionVO toVO(Question q, boolean withAnswer, Long userId) {
        List<QuestionOption> options = listOptions(q.getId());
        List<QuestionVO.OptionVO> optionVOs = options.stream()
                .map(o -> new QuestionVO.OptionVO(o.getOptionKey(), o.getOptionContent())).toList();

        List<QuestionKnowledge> links = qkMapper.selectList(new LambdaQueryWrapper<QuestionKnowledge>()
                .eq(QuestionKnowledge::getQuestionId, q.getId()));
        List<Long> kpIds = links.stream().map(QuestionKnowledge::getKnowledgeId).toList();
        Map<Long, KnowledgePoint> kpMap = kpIds.isEmpty() ? Map.of()
                : kpMapper.selectBatchIds(kpIds).stream()
                    .collect(Collectors.toMap(KnowledgePoint::getId, Function.identity()));
        List<QuestionVO.KpVO> kps = links.stream()
                .sorted((a, b) -> Integer.compare(b.getIsPrimary() == null ? 0 : b.getIsPrimary(),
                        a.getIsPrimary() == null ? 0 : a.getIsPrimary()))
                .map(l -> kpMap.get(l.getKnowledgeId()))
                .filter(k -> k != null)
                .map(k -> new QuestionVO.KpVO(k.getId(), k.getName()))
                .toList();

        QuestionVO.AnalysisVO analysisVO = null;
        String standardAnswer = null;
        if (withAnswer) {
            standardAnswer = q.getStandardAnswer();
            QuestionAnalysis analysis = analysisMapper.selectOne(new LambdaQueryWrapper<QuestionAnalysis>()
                    .eq(QuestionAnalysis::getQuestionId, q.getId())
                    .orderByDesc(QuestionAnalysis::getVersion).last("limit 1"));
            if (analysis != null) {
                Map<String, String> map = new LinkedHashMap<>();
                try {
                    if (analysis.getOptionAnalysis() != null && !analysis.getOptionAnalysis().isBlank()) {
                        map = objectMapper.readValue(analysis.getOptionAnalysis(), new TypeReference<>() {
                        });
                    }
                } catch (Exception ignored) {
                    // 解析 JSON 损坏时忽略，不影响题目展示
                }
                analysisVO = new QuestionVO.AnalysisVO(analysis.getCorrectExplanation(),
                        map, analysis.getMemoryTips());
            }
        }

        Boolean favorite = false;
        if (userId != null) {
            favorite = favoriteMapper.selectCount(new LambdaQueryWrapper<FavoriteQuestion>()
                    .eq(FavoriteQuestion::getUserId, userId)
                    .eq(FavoriteQuestion::getQuestionId, q.getId())) > 0;
        }

        return QuestionVO.builder()
                .id(q.getId())
                .bankId(q.getBankId())
                .content(q.getContent())
                .questionType(q.getQuestionType())
                .difficulty(q.getDifficulty())
                .options(optionVOs)
                .knowledgePoints(kps)
                .standardAnswer(standardAnswer)
                .analysis(analysisVO)
                .favorite(favorite)
                .build();
    }

    public List<QuestionOption> listOptions(Long questionId) {
        return optionMapper.selectList(new LambdaQueryWrapper<QuestionOption>()
                .eq(QuestionOption::getQuestionId, questionId)
                .orderByAsc(QuestionOption::getSortOrder));
    }

    public List<AiService.Option> aiOptions(Long questionId) {
        List<AiService.Option> list = new ArrayList<>();
        for (QuestionOption o : listOptions(questionId)) {
            list.add(new AiService.Option(o.getOptionKey(), o.getOptionContent()));
        }
        return list;
    }

    private void touchBank(Long bankId) {
        QuestionBank bank = bankMapper.selectById(bankId);
        if (bank != null) {
            Long count = questionMapper.selectCount(new LambdaQueryWrapper<Question>()
                    .eq(Question::getBankId, bankId));
            bank.setQuestionCount(count == null ? 0 : count.intValue());
            bank.setUpdatedAt(LocalDateTime.now());
            bankMapper.updateById(bank);
        }
    }
}
