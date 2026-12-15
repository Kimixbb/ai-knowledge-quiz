package com.knowpoint.knowledge.controller;

import com.knowpoint.analysis.entity.UserKnowledge;
import com.knowpoint.analysis.service.MasteryService;
import com.knowpoint.common.result.PageResult;
import com.knowpoint.common.result.Result;
import com.knowpoint.common.security.UserContext;
import com.knowpoint.knowledge.entity.KnowledgePoint;
import com.knowpoint.knowledge.service.KnowledgeService;
import com.knowpoint.question.service.QuestionService;
import com.knowpoint.question.vo.QuestionVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class KnowledgeController {

    private final KnowledgeService knowledgeService;
    private final MasteryService masteryService;
    private final QuestionService questionService;

    public record AnalyzeReq(@NotNull Long questionId) {
    }

    public record AssignKnowledgeReq(@NotNull Long primaryKpId, List<Long> secondaryKpIds) {
    }

    public record KpReq(@NotBlank String name, Long subjectId, Long parentId, String description, Integer weight) {
    }

    @GetMapping("/knowledge/tree")
    public Result<List<KnowledgeService.KpNode>> tree(@RequestParam(required = false) Long subjectId) {
        return Result.ok(knowledgeService.tree(subjectId, UserContext.requireId()));
    }

    @GetMapping("/knowledge/{id}")
    public Result<Map<String, Object>> detail(@PathVariable Long id) {
        return Result.ok(knowledgeService.detail(id, UserContext.requireId()));
    }

    @GetMapping("/knowledge/{id}/questions")
    public Result<PageResult<QuestionVO>> questions(@PathVariable Long id,
                                                    @RequestParam(defaultValue = "1") int page,
                                                    @RequestParam(defaultValue = "10") int size) {
        List<Long> ids = knowledgeService.questionIdsOf(id, UserContext.requireId());
        int from = Math.min(ids.size(), Math.max(0, (page - 1) * size));
        int to = Math.min(ids.size(), from + size);
        List<QuestionVO> vos = new ArrayList<>();
        for (Long qid : ids.subList(from, to)) {
            vos.add(questionService.detail(qid, false, UserContext.requireId()));
        }
        return Result.ok(PageResult.of(vos, ids.size(), page, size));
    }

    @GetMapping("/knowledge/{id}/mastery")
    public Result<UserKnowledge> mastery(@PathVariable Long id) {
        UserKnowledge uk = masteryService.find(UserContext.requireId(), id);
        return Result.ok(uk);
    }

    @PostMapping("/knowledge/analyze")
    public Result<KnowledgeService.ClassifyVO> analyze(@Valid @RequestBody AnalyzeReq req) {
        return Result.ok(knowledgeService.classify(req.questionId(), UserContext.requireId()));
    }

    @PutMapping("/questions/{id}/knowledge")
    public Result<KnowledgeService.ClassifyVO> assignKnowledge(@PathVariable Long id,
                                                               @Valid @RequestBody AssignKnowledgeReq req) {
        return Result.ok(knowledgeService.assignKnowledge(id, req.primaryKpId(),
                req.secondaryKpIds(), UserContext.requireId()));
    }

    @PostMapping("/knowledge")
    public Result<KnowledgePoint> create(@Valid @RequestBody KpReq req) {
        return Result.ok(knowledgeService.create(req.name(), req.subjectId(), req.parentId(),
                req.description(), req.weight()));
    }

    @PutMapping("/knowledge/{id}")
    public Result<KnowledgePoint> update(@PathVariable Long id, @RequestBody KpReq req) {
        return Result.ok(knowledgeService.update(id, req.name(), req.description(), req.weight()));
    }

    @GetMapping("/banks/{bankId}/coverage")
    public Result<List<Map<String, Object>>> coverage(@PathVariable Long bankId) {
        return Result.ok(knowledgeService.coverage(bankId, UserContext.requireId()));
    }
}
