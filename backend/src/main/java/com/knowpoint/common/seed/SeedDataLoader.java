package com.knowpoint.common.seed;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowpoint.bank.entity.QuestionBank;
import com.knowpoint.bank.entity.Subject;
import com.knowpoint.bank.mapper.QuestionBankMapper;
import com.knowpoint.bank.mapper.SubjectMapper;
import com.knowpoint.common.config.KnowpointProperties;
import com.knowpoint.knowledge.entity.KnowledgePoint;
import com.knowpoint.knowledge.entity.QuestionAnalysis;
import com.knowpoint.knowledge.entity.QuestionKnowledge;
import com.knowpoint.knowledge.mapper.KnowledgePointMapper;
import com.knowpoint.knowledge.mapper.QuestionAnalysisMapper;
import com.knowpoint.knowledge.mapper.QuestionKnowledgeMapper;
import com.knowpoint.question.entity.Question;
import com.knowpoint.question.entity.QuestionOption;
import com.knowpoint.question.mapper.QuestionMapper;
import com.knowpoint.question.mapper.QuestionOptionMapper;
import com.knowpoint.user.entity.User;
import com.knowpoint.user.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * 首次启动初始化：内置演示账号 + 驾考科目一示例题库。
 * 只有题库为空时才灌数据，重复启动不会产生重复题目。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SeedDataLoader implements ApplicationRunner {

    private final UserMapper userMapper;
    private final SubjectMapper subjectMapper;
    private final QuestionBankMapper bankMapper;
    private final QuestionMapper questionMapper;
    private final QuestionOptionMapper optionMapper;
    private final KnowledgePointMapper kpMapper;
    private final QuestionKnowledgeMapper qkMapper;
    private final QuestionAnalysisMapper analysisMapper;
    private final PasswordEncoder passwordEncoder;
    private final ObjectMapper objectMapper;
    private final KnowpointProperties props;

    @Override
    public void run(ApplicationArguments args) throws Exception {
        Long adminId = ensureUser("admin", "admin123", "ADMIN", "管理员");
        ensureUser("demo", "demo123", "USER", "演示同学");

        if (!props.getDemo().isSeedSampleBank()) {
            return;
        }
        Long count = questionMapper.selectCount(null);
        if (count != null && count > 0) {
            log.info("题库已有 {} 道题，跳过示例数据初始化", count);
            return;
        }
        try (InputStream in = new ClassPathResource("db/seed-bank.json").getInputStream()) {
            JsonNode root = objectMapper.readTree(in);
            seed(root, adminId);
        }
    }

    private Long ensureUser(String username, String rawPassword, String role, String nickname) {
        User exists = userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getUsername, username));
        if (exists != null) {
            return exists.getId();
        }
        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setRole(role);
        user.setStatus(1);
        user.setCreatedAt(LocalDateTime.now());
        user.setUpdatedAt(LocalDateTime.now());
        userMapper.insert(user);
        log.info("已创建账号 {} / {}（{}）", username, rawPassword, nickname);
        return user.getId();
    }

    private void seed(JsonNode root, Long adminId) {
        JsonNode subjectNode = root.path("subject");
        Subject subject = new Subject();
        subject.setName(subjectNode.path("name").asText("驾考科目一"));
        subject.setDescription(subjectNode.path("description").asText(""));
        subject.setStatus(1);
        subject.setCreatedAt(LocalDateTime.now());
        subjectMapper.insert(subject);

        Map<String, Long> chapterIds = new HashMap<>();
        Map<String, Long> kpIds = new HashMap<>();
        for (JsonNode chapter : root.path("chapters")) {
            KnowledgePoint cp = new KnowledgePoint();
            cp.setSubjectId(subject.getId());
            cp.setName(chapter.path("name").asText());
            cp.setDescription(chapter.path("description").asText());
            cp.setLevel(1);
            cp.setSourceType("MANUAL");
            cp.setExamWeight(5);
            cp.setStatus(1);
            cp.setCreatedAt(LocalDateTime.now());
            kpMapper.insert(cp);
            chapterIds.put(cp.getName(), cp.getId());

            for (JsonNode child : chapter.path("children")) {
                KnowledgePoint kp = new KnowledgePoint();
                kp.setSubjectId(subject.getId());
                kp.setParentId(cp.getId());
                kp.setName(child.path("name").asText());
                kp.setDescription(child.path("description").asText());
                kp.setLevel(2);
                kp.setSourceType("MANUAL");
                kp.setExamWeight(4);
                kp.setStatus(1);
                kp.setCreatedAt(LocalDateTime.now());
                kpMapper.insert(kp);
                kpIds.put(kp.getName(), kp.getId());
            }
        }

        QuestionBank bank = new QuestionBank();
        bank.setName(root.path("bank").path("name").asText("科目一 · 公共题库"));
        bank.setSubjectId(subject.getId());
        bank.setOwnerId(adminId);
        bank.setVisibility("PUBLIC");
        bank.setDescription(root.path("bank").path("description").asText(""));
        bank.setStatus(1);
        bank.setQuestionCount(0);
        bank.setCreatedAt(LocalDateTime.now());
        bank.setUpdatedAt(LocalDateTime.now());
        bank.setDeleted(0);
        bankMapper.insert(bank);

        int total = 0;
        for (JsonNode qn : root.path("questions")) {
            Question q = new Question();
            q.setBankId(bank.getId());
            q.setContent(qn.path("content").asText());
            q.setQuestionType("SINGLE_CHOICE");
            q.setStandardAnswer(qn.path("answer").asText());
            q.setDifficulty(qn.path("difficulty").asInt(3));
            q.setSource("内置示例题库");
            q.setCreatorId(adminId);
            q.setStatus(1);
            q.setCreatedAt(LocalDateTime.now());
            q.setUpdatedAt(LocalDateTime.now());
            q.setDeleted(0);
            questionMapper.insert(q);

            int order = 0;
            JsonNode options = qn.path("options");
            Iterator<String> keys = options.fieldNames();
            while (keys.hasNext()) {
                String key = keys.next();
                QuestionOption option = new QuestionOption();
                option.setQuestionId(q.getId());
                option.setOptionKey(key);
                option.setOptionContent(options.path(key).asText());
                option.setSortOrder(order++);
                optionMapper.insert(option);
            }

            Long kpId = kpIds.get(qn.path("kp").asText());
            if (kpId == null) {
                kpId = chapterIds.get(qn.path("chapter").asText());
            }
            if (kpId != null) {
                QuestionKnowledge link = new QuestionKnowledge();
                link.setQuestionId(q.getId());
                link.setKnowledgeId(kpId);
                link.setConfidence(BigDecimal.valueOf(0.95));
                link.setIsPrimary(1);
                qkMapper.insert(link);
            }

            QuestionAnalysis analysis = new QuestionAnalysis();
            analysis.setQuestionId(q.getId());
            analysis.setCorrectExplanation(qn.path("explanation").asText(""));
            analysis.setOptionAnalysis("{}");
            analysis.setMemoryTips(qn.path("tips").asText(""));
            analysis.setModelName("seed");
            analysis.setVersion(1);
            analysis.setCreatedAt(LocalDateTime.now());
            analysisMapper.insert(analysis);
            total++;
        }

        bank.setQuestionCount(total);
        bankMapper.updateById(bank);
        log.info("示例题库初始化完成：{} 个章节、{} 个知识点、{} 道题", chapterIds.size(), kpIds.size(), total);
    }
}
