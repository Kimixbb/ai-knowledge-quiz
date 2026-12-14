package com.knowpoint.ai.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.knowpoint.ai.AiService;
import com.knowpoint.ai.entity.AiChatMessage;
import com.knowpoint.ai.entity.AiChatSession;
import com.knowpoint.ai.mapper.AiChatMessageMapper;
import com.knowpoint.ai.mapper.AiChatSessionMapper;
import com.knowpoint.common.exception.BizException;
import com.knowpoint.practice.entity.AnswerRecord;
import com.knowpoint.practice.mapper.AnswerRecordMapper;
import com.knowpoint.practice.service.PracticeSessionStore;
import com.knowpoint.question.service.QuestionService;
import com.knowpoint.question.vo.QuestionVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ChatService {

    private final AiChatSessionMapper sessionMapper;
    private final AiChatMessageMapper messageMapper;
    private final QuestionService questionService;
    private final AnswerRecordMapper answerMapper;
    private final PracticeSessionStore practiceSessionStore;
    private final AiService aiService;

    @Transactional
    public Map<String, Object> createSession(Long userId, Long questionId, String title) {
        AiChatSession session = new AiChatSession();
        session.setUserId(userId);
        session.setQuestionId(questionId);
        session.setTitle(title == null ? (questionId == null ? "学习答疑" : "题目答疑") : title);
        session.setCreatedAt(LocalDateTime.now());
        session.setUpdatedAt(LocalDateTime.now());
        sessionMapper.insert(session);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("sessionId", session.getId());
        m.put("title", session.getTitle());
        m.put("questionId", questionId);
        return m;
    }

    @Transactional
    public Map<String, Object> send(Long userId, Long sessionId, Long questionId, String userMessage,
                                    String practiceSessionId) {
        if (userMessage == null || userMessage.isBlank()) {
            throw new BizException("消息不能为空");
        }
        AiChatSession session;
        if (sessionId == null) {
            Long qid = questionId;
            Map<String, Object> created = createSession(userId, qid, null);
            sessionId = (Long) created.get("sessionId");
        }
        session = sessionMapper.selectById(sessionId);
        if (session == null || !userId.equals(session.getUserId())) {
            throw BizException.notFound("会话");
        }
        Long qid = questionId != null ? questionId : session.getQuestionId();

        List<AiChatMessage> historyEntities = messageMapper.selectList(new LambdaQueryWrapper<AiChatMessage>()
                .eq(AiChatMessage::getSessionId, sessionId)
                .orderByDesc(AiChatMessage::getId)
                .last("limit 6"));
        List<AiService.Turn> turns = new ArrayList<>();
        for (int i = historyEntities.size() - 1; i >= 0; i--) {
            AiChatMessage h = historyEntities.get(i);
            turns.add(new AiService.Turn(h.getRole(), h.getContent()));
        }

        AiService.QuestionContext context = buildContext(qid, userId, practiceSessionId);

        AiChatMessage userMsg = new AiChatMessage();
        userMsg.setSessionId(sessionId);
        userMsg.setRole("user");
        userMsg.setContent(userMessage);
        userMsg.setQuestionId(qid);
        userMsg.setCreatedAt(LocalDateTime.now());
        messageMapper.insert(userMsg);

        String answer = aiService.chat(context, turns, userMessage);

        AiChatMessage aiMsg = new AiChatMessage();
        aiMsg.setSessionId(sessionId);
        aiMsg.setRole("assistant");
        aiMsg.setContent(answer);
        aiMsg.setQuestionId(qid);
        aiMsg.setCreatedAt(LocalDateTime.now());
        messageMapper.insert(aiMsg);

        session.setUpdatedAt(LocalDateTime.now());
        sessionMapper.updateById(session);

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("sessionId", sessionId);
        m.put("answer", answer);
        m.put("messageId", aiMsg.getId());
        return m;
    }

    private AiService.QuestionContext buildContext(Long questionId, Long userId, String practiceSessionId) {
        if (questionId == null) {
            return new AiService.QuestionContext("（用户未指定题目，可做通用学科答疑）",
                    List.of(), "", null, List.of(), null);
        }
        boolean practiceContext = practiceSessionId != null && !practiceSessionId.isBlank();
        boolean revealAnswer = true;
        if (practiceContext) {
            PracticeSessionStore.SessionState practiceSession = practiceSessionStore.get(practiceSessionId);
            if (practiceSession == null || !userId.equals(practiceSession.getUserId())
                    || !practiceSession.getQuestionIds().contains(questionId)) {
                throw BizException.forbidden("题目不属于当前练习会话");
            }
            Long answered = answerMapper.selectCount(new LambdaQueryWrapper<AnswerRecord>()
                    .eq(AnswerRecord::getSessionId, practiceSessionId)
                    .eq(AnswerRecord::getUserId, userId)
                    .eq(AnswerRecord::getQuestionId, questionId));
            revealAnswer = answered != null && answered > 0;
        }
        QuestionVO vo = questionService.detail(questionId, revealAnswer, userId);
        List<AiService.Option> options = vo.getOptions().stream()
                .map(o -> new AiService.Option(o.key(), o.content())).toList();
        List<String> kps = vo.getKnowledgePoints() == null ? List.of()
                : vo.getKnowledgePoints().stream().map(QuestionVO.KpVO::name).toList();
        LambdaQueryWrapper<AnswerRecord> lastAnswerQuery = new LambdaQueryWrapper<AnswerRecord>()
                .eq(AnswerRecord::getUserId, userId)
                .eq(AnswerRecord::getQuestionId, questionId)
                .eq(practiceContext, AnswerRecord::getSessionId, practiceSessionId)
                .orderByDesc(AnswerRecord::getId)
                .last("limit 1");
        AnswerRecord last = answerMapper.selectOne(lastAnswerQuery);
        String explanation = vo.getAnalysis() == null ? null : vo.getAnalysis().correctExplanation();
        String contextAnswer = revealAnswer ? vo.getStandardAnswer() : "用户尚未提交本题，不得提供或暗示标准答案";
        return new AiService.QuestionContext(vo.getContent(), options, contextAnswer,
                last == null ? null : last.getSelectedAnswer(), kps, explanation);
    }

    public List<Map<String, Object>> sessions(Long userId) {
        List<AiChatSession> list = sessionMapper.selectList(new LambdaQueryWrapper<AiChatSession>()
                .eq(AiChatSession::getUserId, userId)
                .orderByDesc(AiChatSession::getUpdatedAt)
                .last("limit 30"));
        List<Map<String, Object>> result = new ArrayList<>();
        for (AiChatSession s : list) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", s.getId());
            m.put("title", s.getTitle());
            m.put("questionId", s.getQuestionId());
            m.put("updatedAt", s.getUpdatedAt());
            m.put("messageCount", messageMapper.selectCount(new LambdaQueryWrapper<AiChatMessage>()
                    .eq(AiChatMessage::getSessionId, s.getId())));
            result.add(m);
        }
        return result;
    }

    public List<Map<String, Object>> messages(Long userId, Long sessionId) {
        AiChatSession session = sessionMapper.selectById(sessionId);
        if (session == null || !userId.equals(session.getUserId())) {
            throw BizException.notFound("会话");
        }
        List<AiChatMessage> list = messageMapper.selectList(new LambdaQueryWrapper<AiChatMessage>()
                .eq(AiChatMessage::getSessionId, sessionId)
                .orderByAsc(AiChatMessage::getId));
        List<Map<String, Object>> result = new ArrayList<>();
        for (AiChatMessage msg : list) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", msg.getId());
            m.put("role", msg.getRole());
            m.put("content", msg.getContent());
            m.put("createdAt", msg.getCreatedAt());
            result.add(m);
        }
        return result;
    }
}
