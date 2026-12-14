package com.knowpoint.ai.controller;

import com.knowpoint.ai.AiService;
import com.knowpoint.ai.service.ChatService;
import com.knowpoint.common.result.Result;
import com.knowpoint.common.security.UserContext;
import com.knowpoint.question.service.QuestionService;
import com.knowpoint.question.vo.QuestionVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/ai")
@RequiredArgsConstructor
public class AiController {

    private final ChatService chatService;
    private final QuestionService questionService;
    private final AiService aiService;

    public record ChatReq(Long sessionId, Long questionId, @NotBlank String message, String practiceSessionId) {
    }

    @PostMapping("/questions/{id}/explain")
    public Result<QuestionVO> explain(@PathVariable Long id) {
        return Result.ok(questionService.analyze(id, UserContext.requireId()));
    }

    @PostMapping("/questions/{id}/similar")
    public Result<String> similar(@PathVariable Long id) {
        Long userId = UserContext.requireId();
        questionService.requireAnalysisAccess(id, userId);
        QuestionVO vo = questionService.detail(id, true, userId);
        List<AiService.Option> options = vo.getOptions().stream()
                .map(o -> new AiService.Option(o.key(), o.content())).toList();
        return Result.ok(aiService.similar(new AiService.ExplainInput(
                vo.getContent(), options, vo.getStandardAnswer())));
    }

    @PostMapping("/chat")
    public Result<Map<String, Object>> chat(@Valid @RequestBody ChatReq req) {
        return Result.ok(chatService.send(UserContext.requireId(), req.sessionId(),
                req.questionId(), req.message(), req.practiceSessionId()));
    }

    @GetMapping("/chat/sessions")
    public Result<List<Map<String, Object>>> sessions() {
        return Result.ok(chatService.sessions(UserContext.requireId()));
    }

    @GetMapping("/chat/sessions/{id}/messages")
    public Result<List<Map<String, Object>>> messages(@PathVariable Long id) {
        return Result.ok(chatService.messages(UserContext.requireId(), id));
    }
}
