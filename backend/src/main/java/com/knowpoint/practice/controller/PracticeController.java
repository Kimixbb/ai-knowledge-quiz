package com.knowpoint.practice.controller;

import com.knowpoint.common.result.Result;
import com.knowpoint.common.security.UserContext;
import com.knowpoint.practice.service.PracticeService;
import com.knowpoint.question.vo.QuestionVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class PracticeController {

    private final PracticeService practiceService;

    public record SessionReq(String mode, Long bankId, Long knowledgeId, Long questionId, Integer size) {
    }

    public record AnswerReq(@NotNull Long questionId, String selectedAnswer, String sessionId,
                            Integer durationSeconds, String mode) {
    }

    @PostMapping("/practice/sessions")
    public Result<PracticeService.SessionVO> create(@Valid @RequestBody SessionReq req) {
        return Result.ok(practiceService.create(req.mode(), req.bankId(), req.knowledgeId(),
                req.questionId(), req.size(), UserContext.requireId()));
    }

    @GetMapping("/practice/sessions/{id}")
    public Result<PracticeService.SessionStateVO> session(@PathVariable String id) {
        return Result.ok(practiceService.sessionState(id, UserContext.requireId()));
    }

    @GetMapping("/practice/sessions/{id}/next")
    public Result<QuestionVO> next(@PathVariable String id, @RequestParam(defaultValue = "0") int index) {
        return Result.ok(practiceService.next(id, index, UserContext.requireId()));
    }

    @PostMapping("/practice/answers")
    public Result<PracticeService.AnswerResultVO> answer(@Valid @RequestBody AnswerReq req) {
        return Result.ok(practiceService.submit(new PracticeService.AnswerReq(
                req.sessionId(), req.questionId(), req.selectedAnswer(), req.durationSeconds(), req.mode()),
                UserContext.requireId()));
    }

    @GetMapping("/practice/sessions/{id}/summary")
    public Result<Map<String, Object>> summary(@PathVariable String id) {
        return Result.ok(practiceService.summary(id, UserContext.requireId()));
    }

    @GetMapping("/practice/history")
    public Result<List<Map<String, Object>>> history(@RequestParam(defaultValue = "1") int page,
                                                     @RequestParam(defaultValue = "20") int size) {
        return Result.ok(practiceService.history(UserContext.requireId(), page, size));
    }
}
