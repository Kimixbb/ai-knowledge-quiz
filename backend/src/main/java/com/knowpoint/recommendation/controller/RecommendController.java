package com.knowpoint.recommendation.controller;

import com.knowpoint.common.result.Result;
import com.knowpoint.common.security.UserContext;
import com.knowpoint.recommendation.service.RecommendService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/recommendations")
@RequiredArgsConstructor
public class RecommendController {

    private final RecommendService recommendService;

    @GetMapping
    public Result<List<RecommendService.RecVO>> recommend(@RequestParam(defaultValue = "10") int size) {
        return Result.ok(recommendService.generate(UserContext.requireId(), size));
    }

    @GetMapping("/pending")
    public Result<List<Map<String, Object>>> pending() {
        return Result.ok(recommendService.latestBatch(UserContext.requireId()));
    }

    @PostMapping("/{id}/complete")
    public Result<Void> complete(@PathVariable Long id) {
        recommendService.complete(id, UserContext.requireId());
        return Result.ok();
    }
}
