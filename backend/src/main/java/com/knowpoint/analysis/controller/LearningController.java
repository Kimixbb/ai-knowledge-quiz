package com.knowpoint.analysis.controller;

import com.knowpoint.analysis.service.LearningService;
import com.knowpoint.analysis.service.MasteryService;
import com.knowpoint.common.result.Result;
import com.knowpoint.common.security.UserContext;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/learning")
@RequiredArgsConstructor
public class LearningController {

    private final LearningService learningService;
    private final MasteryService masteryService;

    @GetMapping("/overview")
    public Result<Map<String, Object>> overview() {
        return Result.ok(learningService.overview(UserContext.requireId()));
    }

    @GetMapping("/mastery")
    public Result<List<MasteryService.MasteryVO>> mastery() {
        return Result.ok(masteryService.list(UserContext.requireId()));
    }

    @GetMapping("/trend")
    public Result<List<Map<String, Object>>> trend(@RequestParam(defaultValue = "7") int days) {
        return Result.ok(learningService.trend(UserContext.requireId(), days));
    }

    @GetMapping("/report")
    public Result<Map<String, Object>> report() {
        return Result.ok(learningService.report(UserContext.requireId()));
    }

    public record PlanReq(Integer targetCount) {
    }

    @GetMapping("/plan")
    public Result<Map<String, Object>> plan() {
        return Result.ok(learningService.plan(UserContext.requireId()));
    }

    @PutMapping("/plan")
    public Result<Map<String, Object>> updatePlan(@RequestBody PlanReq req) {
        return Result.ok(learningService.updatePlan(UserContext.requireId(), req.targetCount()));
    }
}
