package com.knowpoint.exam.controller;

import com.knowpoint.common.result.Result;
import com.knowpoint.common.security.UserContext;
import com.knowpoint.exam.service.ExamService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/exams")
@RequiredArgsConstructor
public class ExamController {

    private final ExamService examService;

    public record StartReq(Long bankId,
                           @Min(1) @Max(200) Integer count,
                           @Min(1) @Max(180) Integer minutes) {
    }

    @PostMapping
    public Result<ExamService.StartVO> start(@Valid @RequestBody(required = false) StartReq req) {
        StartReq r = req == null ? new StartReq(null, 100, 45) : req;
        return Result.ok(examService.start(UserContext.requireId(), r.bankId(), r.count(), r.minutes()));
    }

    @PostMapping("/{examId}/submit")
    public Result<ExamService.ResultVO> submit(@PathVariable String examId,
                                               @RequestBody ExamService.SubmitReq req) {
        return Result.ok(examService.submit(examId, UserContext.requireId(),
                req.answers(), req.durationSeconds()));
    }

    @GetMapping("/records")
    public Result<List<ExamService.RecordVO>> records(@RequestParam(defaultValue = "10") int limit) {
        return Result.ok(examService.records(UserContext.requireId(), limit));
    }

    @GetMapping("/records/{id}")
    public Result<java.util.Map<String, Object>> recordDetail(@PathVariable Long id) {
        return Result.ok(examService.recordDetail(id, UserContext.requireId()));
    }
}
