package com.knowpoint.question.service;

import com.knowpoint.bank.entity.QuestionBank;
import com.knowpoint.bank.mapper.QuestionBankMapper;
import com.knowpoint.common.exception.BizException;
import com.knowpoint.common.security.JwtUtil;
import com.knowpoint.practice.service.PracticeService;
import com.knowpoint.question.dto.QuestionCreateReq;
import com.knowpoint.question.vo.QuestionVO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:question-access-control;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;NON_KEYWORDS=USER,VALUE,KEY,YEAR,DAY,MONTH",
        "knowpoint.ai.provider=mock"
})
@AutoConfigureMockMvc
class QuestionAccessControlIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private PracticeService practiceService;

    @Autowired
    private QuestionBankMapper bankMapper;

    @Autowired
    private QuestionService questionService;

    @Test
    void allowsAuthorizedPreviewButProtectsAnswersDuringPractice() throws Exception {
        String token = token(2L, "demo", "USER");

        mockMvc.perform(get("/api/v1/questions/1").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.standardAnswer").isNotEmpty())
                .andExpect(jsonPath("$.data.analysis").isNotEmpty());
        mockMvc.perform(post("/api/v1/questions/1/analyze").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403));
        mockMvc.perform(post("/api/v1/questions/1/analyze")
                        .header("Authorization", bearer(token(1L, "admin", "ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.standardAnswer").isNotEmpty());

        PracticeService.SessionVO session = practiceService.create("SINGLE", null, null, 2L, 1, 2L);
        assertNull(session.first().getStandardAnswer());
        assertNull(session.first().getAnalysis());
        assertNull(practiceService.next(session.sessionId(), 0, 2L).getStandardAnswer());
        PracticeService.SessionQuestionVO pending = practiceService.sessionState(session.sessionId(), 2L)
                .questions().get(0);
        assertNull(pending.standardAnswer());
        assertNull(pending.question().getStandardAnswer());

        PracticeService.AnswerResultVO answer = practiceService.submit(
                new PracticeService.AnswerReq(session.sessionId(), 2L, "Z", 2, "SINGLE"), 2L);
        assertNotNull(answer.standardAnswer());
        PracticeService.SessionQuestionVO answered = practiceService.sessionState(session.sessionId(), 2L)
                .questions().get(0);
        assertNotNull(answered.standardAnswer());
    }

    @Test
    void enforcesPrivateBankAccessForDetailAndPractice() throws Exception {
        QuestionBank bank = new QuestionBank();
        bank.setName("管理员私人题库");
        bank.setSubjectId(1L);
        bank.setOwnerId(1L);
        bank.setVisibility("PRIVATE");
        bank.setStatus(1);
        bank.setQuestionCount(0);
        bank.setCreatedAt(LocalDateTime.now());
        bank.setUpdatedAt(LocalDateTime.now());
        bank.setDeleted(0);
        bankMapper.insert(bank);
        QuestionVO question = questionService.create(new QuestionCreateReq(bank.getId(), "私人题目",
                List.of(new QuestionCreateReq.OptionReq("A", "正确"),
                        new QuestionCreateReq.OptionReq("B", "错误")), "A", 3, "test"), 1L);

        mockMvc.perform(get("/api/v1/questions/" + question.getId())
                        .header("Authorization", bearer(token(2L, "demo", "USER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403));
        mockMvc.perform(post("/api/v1/practice/sessions")
                        .header("Authorization", bearer(token(2L, "demo", "USER")))
                        .contentType("application/json")
                        .content("{\"mode\":\"SINGLE\",\"questionId\":" + question.getId() + ",\"size\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403));
        mockMvc.perform(get("/api/v1/questions/" + question.getId())
                        .header("Authorization", bearer(token(1L, "admin", "ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.standardAnswer").value("A"));
    }

    @Test
    void rejectsDetailRequestWithoutUserId() {
        BizException error = assertThrows(BizException.class,
                () -> questionService.detail(1L, false, null));

        assertEquals(401, error.getCode());
    }

    private String token(Long userId, String username, String role) {
        return jwtUtil.generate(userId, username, role);
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
