package com.knowpoint.practice.controller;

import com.knowpoint.common.result.Result;
import com.knowpoint.common.security.UserContext;
import com.knowpoint.practice.service.PracticeService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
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
public class WrongFavoriteController {

    private final PracticeService practiceService;

    public record FavoriteReq(@NotNull Long questionId, Boolean favorite) {
    }

    @GetMapping("/wrong-questions")
    public Result<List<Map<String, Object>>> wrongList(@RequestParam(required = false) Long knowledgeId,
                                                       @RequestParam(defaultValue = "1") int page,
                                                       @RequestParam(defaultValue = "20") int size) {
        return Result.ok(practiceService.wrongList(UserContext.requireId(), knowledgeId, page, size));
    }

    @PostMapping("/wrong-questions/{id}/master")
    public Result<Void> master(@PathVariable Long id) {
        practiceService.masterWrong(UserContext.requireId(), id);
        return Result.ok();
    }

    @DeleteMapping("/wrong-questions/{questionId}")
    public Result<Void> remove(@PathVariable Long questionId) {
        practiceService.removeWrong(UserContext.requireId(), questionId);
        return Result.ok();
    }

    @GetMapping("/favorites")
    public Result<List<Map<String, Object>>> favorites() {
        return Result.ok(practiceService.favoriteList(UserContext.requireId()));
    }

    @PostMapping("/favorites")
    public Result<Void> favorite(@Valid @RequestBody FavoriteReq req) {
        practiceService.favorite(UserContext.requireId(), req.questionId(),
                req.favorite() == null || req.favorite());
        return Result.ok();
    }

    @DeleteMapping("/favorites/{questionId}")
    public Result<Void> unfavorite(@PathVariable Long questionId) {
        practiceService.favorite(UserContext.requireId(), questionId, false);
        return Result.ok();
    }
}
