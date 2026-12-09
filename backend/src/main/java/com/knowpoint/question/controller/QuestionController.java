package com.knowpoint.question.controller;

import com.knowpoint.common.result.PageResult;
import com.knowpoint.common.result.Result;
import com.knowpoint.common.security.UserContext;
import com.knowpoint.question.dto.QuestionCreateReq;
import com.knowpoint.question.service.ImportService;
import com.knowpoint.question.service.QuestionService;
import com.knowpoint.question.vo.QuestionVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class QuestionController {

    private final QuestionService questionService;
    private final ImportService importService;

    @GetMapping("/questions/{id}")
    public Result<QuestionVO> detail(@PathVariable Long id) {
        return Result.ok(questionService.detail(id, true, UserContext.requireId()));
    }

    @PostMapping("/questions")
    public Result<QuestionVO> create(@Valid @RequestBody QuestionCreateReq req) {
        return Result.ok(questionService.create(req, UserContext.requireId()));
    }

    @PutMapping("/questions/{id}")
    public Result<QuestionVO> update(@PathVariable Long id, @Valid @RequestBody QuestionCreateReq req) {
        return Result.ok(questionService.update(id, req, UserContext.requireId()));
    }

    @DeleteMapping("/questions/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        questionService.delete(id, UserContext.requireId());
        return Result.ok();
    }

    @GetMapping("/questions/{id}/analysis")
    public Result<QuestionVO> analysis(@PathVariable Long id) {
        return Result.ok(questionService.detail(id, true, UserContext.requireId()));
    }

    @PostMapping("/questions/{id}/analyze")
    public Result<QuestionVO> analyze(@PathVariable Long id) {
        return Result.ok(questionService.analyze(id, UserContext.requireId()));
    }

    @GetMapping("/banks/{bankId}/questions")
    public Result<PageResult<QuestionVO>> bankQuestions(@PathVariable Long bankId,
                                                        @RequestParam(defaultValue = "1") int page,
                                                        @RequestParam(defaultValue = "20") int size) {
        return Result.ok(questionService.pageByBank(bankId, page, size, UserContext.requireId()));
    }

    @PostMapping("/banks/{bankId}/import")
    public Result<ImportService.ImportResult> importQuestions(@PathVariable Long bankId,
                                                              @RequestParam("file") MultipartFile file) {
        return Result.ok(importService.importFile(file, bankId, UserContext.requireId()));
    }
}
