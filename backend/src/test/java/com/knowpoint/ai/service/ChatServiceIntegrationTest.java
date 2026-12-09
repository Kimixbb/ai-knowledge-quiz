package com.knowpoint.ai.service;

import com.knowpoint.ai.AiService;
import com.knowpoint.practice.service.PracticeService;
import com.knowpoint.question.service.QuestionService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:ai-chat-session;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;NON_KEYWORDS=USER,VALUE,KEY,YEAR,DAY,MONTH",
        "knowpoint.ai.provider=mock"
})
class ChatServiceIntegrationTest {

    @Autowired
    private ChatService chatService;

    @Autowired
    private PracticeService practiceService;

    @Autowired
    private QuestionService questionService;

    @MockitoBean
    private AiService aiService;

    @Test
    void usesCurrentPracticeSessionInsteadOfHistoricalAnswers() {
        when(aiService.chat(any(), anyList(), anyString())).thenReturn("ok");
        String standardAnswer = questionService.detail(1L, true, 2L).getStandardAnswer();
        PracticeService.SessionVO oldSession = practiceService.create("SINGLE", null, null, 1L, 1, 2L);
        practiceService.submit(new PracticeService.AnswerReq(
                oldSession.sessionId(), 1L, standardAnswer, 2, "SINGLE"), 2L);
        PracticeService.SessionVO currentSession = practiceService.create("SINGLE", null, null, 1L, 1, 2L);

        var firstResponse = chatService.send(2L, null, 1L, "为什么？", currentSession.sessionId());
        practiceService.submit(new PracticeService.AnswerReq(
                currentSession.sessionId(), 1L, "Z", 3, "SINGLE"), 2L);
        chatService.send(2L, (Long) firstResponse.get("sessionId"), 1L, "解释一下", currentSession.sessionId());

        ArgumentCaptor<AiService.QuestionContext> context = ArgumentCaptor.forClass(AiService.QuestionContext.class);
        verify(aiService, times(2)).chat(context.capture(), anyList(), anyString());
        List<AiService.QuestionContext> contexts = context.getAllValues();
        assertEquals("用户尚未提交本题，不得提供或暗示标准答案", contexts.get(0).answer());
        assertNull(contexts.get(0).selectedAnswer());
        assertEquals(standardAnswer, contexts.get(1).answer());
        assertEquals("Z", contexts.get(1).selectedAnswer());
    }
}
