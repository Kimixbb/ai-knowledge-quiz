package com.knowpoint.question.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.knowpoint.bank.entity.QuestionBank;
import com.knowpoint.bank.mapper.QuestionBankMapper;
import com.knowpoint.common.exception.BizException;
import com.knowpoint.common.security.UserContext;
import com.knowpoint.knowledge.service.KnowledgeService;
import com.knowpoint.question.entity.Question;
import com.knowpoint.question.entity.QuestionOption;
import com.knowpoint.question.mapper.ImportTaskMapper;
import com.knowpoint.question.mapper.QuestionMapper;
import com.knowpoint.question.mapper.QuestionOptionMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:question-import;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;NON_KEYWORDS=USER,VALUE,KEY,YEAR,DAY,MONTH",
        "knowpoint.ai.provider=mock"
})
class ImportServiceIntegrationTest {

    @Autowired
    private ImportService importService;

    @Autowired
    private QuestionBankMapper bankMapper;

    @Autowired
    private QuestionMapper questionMapper;

    @Autowired
    private ImportTaskMapper taskMapper;

    @MockitoSpyBean
    private QuestionOptionMapper optionMapper;

    @MockitoSpyBean
    private KnowledgeService knowledgeService;

    @BeforeEach
    void clearUserContext() {
        UserContext.clear();
    }

    @Test
    void rejectsUnauthorizedImportBeforeCreatingTask() {
        QuestionBank bank = createBank(1L, "PRIVATE");
        long taskCount = taskMapper.selectCount(null);

        BizException error = assertThrows(BizException.class,
                () -> importService.importFile(csv("题干,A,B,答案\n题目,是,否,A\n"), bank.getId(), 2L));

        assertEquals(403, error.getCode());
        assertEquals(taskCount, taskMapper.selectCount(null));
        assertEquals(0, questionsIn(bank.getId()).size());
    }

    @Test
    @Transactional
    void rollsBackFailedRowWithoutAffectingOtherRows() {
        QuestionBank bank = createBank(2L, "PRIVATE");
        doThrow(new IllegalStateException("forced option failure")).when(optionMapper)
                .insert(argThat((QuestionOption option) -> "bad".equals(option.getOptionContent())));

        ImportService.ImportResult result = importService.importFile(csv(
                "题干,A,B,答案\n失败题,bad,否,A\n成功题,是,否,A\n"), bank.getId(), 2L);

        assertEquals(1, result.success());
        assertEquals(1, result.fail());
        List<Question> questions = questionsIn(bank.getId());
        assertEquals(1, questions.size());
        assertEquals("成功题", questions.get(0).getContent());
    }

    @Test
    void keepsQuestionWhenClassificationFails() {
        QuestionBank bank = createBank(2L, "PRIVATE");
        doThrow(new IllegalStateException("forced AI failure")).when(knowledgeService)
                .classify(anyLong(), eq(2L));

        ImportService.ImportResult result = importService.importFile(csv(
                "题干,A,B,答案\n保留题目,是,否,A\n"), bank.getId(), 2L);

        assertEquals(1, result.success());
        assertEquals(0, result.fail());
        assertEquals(1, result.aiFailed());
        assertEquals(1, questionsIn(bank.getId()).size());
    }

    private QuestionBank createBank(Long ownerId, String visibility) {
        QuestionBank bank = new QuestionBank();
        bank.setName("导入测试题库");
        bank.setSubjectId(1L);
        bank.setOwnerId(ownerId);
        bank.setVisibility(visibility);
        bank.setStatus(1);
        bank.setQuestionCount(0);
        bank.setCreatedAt(LocalDateTime.now());
        bank.setUpdatedAt(LocalDateTime.now());
        bank.setDeleted(0);
        bankMapper.insert(bank);
        return bank;
    }

    private MockMultipartFile csv(String content) {
        return new MockMultipartFile("file", "questions.csv", "text/csv",
                content.getBytes(StandardCharsets.UTF_8));
    }

    private List<Question> questionsIn(Long bankId) {
        return questionMapper.selectList(new LambdaQueryWrapper<Question>()
                .eq(Question::getBankId, bankId));
    }
}
