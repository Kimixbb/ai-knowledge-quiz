package com.knowpoint.question.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.knowpoint.bank.entity.QuestionBank;
import com.knowpoint.bank.mapper.QuestionBankMapper;
import com.knowpoint.bank.service.BankService;
import com.knowpoint.common.exception.BizException;
import com.knowpoint.knowledge.entity.QuestionAnalysis;
import com.knowpoint.knowledge.mapper.QuestionAnalysisMapper;
import com.knowpoint.knowledge.service.KnowledgeService;
import com.knowpoint.question.entity.ImportTask;
import com.knowpoint.question.entity.Question;
import com.knowpoint.question.entity.QuestionOption;
import com.knowpoint.question.mapper.ImportTaskMapper;
import com.knowpoint.question.mapper.QuestionMapper;
import com.knowpoint.question.mapper.QuestionOptionMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Excel / CSV 题库导入：解析 → 校验 → 去重 → 入库 → AI 归类。
 * 单行失败不影响其他行；AI 失败也不影响题目入库。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ImportService {

    private final QuestionMapper questionMapper;
    private final QuestionOptionMapper optionMapper;
    private final QuestionAnalysisMapper analysisMapper;
    private final QuestionBankMapper bankMapper;
    private final ImportTaskMapper taskMapper;
    private final KnowledgeService knowledgeService;
    private final BankService bankService;
    private final PlatformTransactionManager transactionManager;

    public record ImportResult(Long taskId, int total, int success, int fail, int duplicate,
                               int aiClassified, int aiFailed, List<String> errors) {
    }

    public ImportResult importFile(MultipartFile file, Long bankId, Long userId) {
        QuestionBank bank = bankService.requireManage(bankId, userId);
        String filename = file.getOriginalFilename() == null ? "unknown" : file.getOriginalFilename();
        String lower = filename.toLowerCase(Locale.ROOT);
        List<Map<String, String>> rows;
        try {
            if (lower.endsWith(".csv") || lower.endsWith(".txt")) {
                rows = readCsv(file);
            } else if (lower.endsWith(".xlsx") || lower.endsWith(".xls")) {
                rows = readExcel(file);
            } else {
                throw new BizException("仅支持 .xlsx / .xls / .csv 文件");
            }
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException("文件解析失败：" + e.getMessage());
        }

        ImportTask task = new ImportTask();
        task.setUserId(userId);
        task.setBankId(bankId);
        task.setFileName(filename);
        task.setStatus("PROCESSING");
        task.setCreatedAt(LocalDateTime.now());
        task.setTotalCount(rows.size());
        taskMapper.insert(task);

        int success = 0;
        int fail = 0;
        int duplicate = 0;
        int aiClassified = 0;
        int aiFailed = 0;
        List<String> errors = new ArrayList<>();
        Set<String> batchContents = new HashSet<>();

        int rowNo = 1;
        for (Map<String, String> row : rows) {
            rowNo++;
            String content = value(row, "content");
            if (content.isBlank()) {
                fail++;
                errors.add("第 " + rowNo + " 行：题干为空");
                continue;
            }
            String answer = value(row, "answer").toUpperCase(Locale.ROOT);
            Map<String, String> options = new LinkedHashMap<>();
            for (String key : List.of("A", "B", "C", "D", "E", "F")) {
                String v = value(row, key);
                if (!v.isBlank()) {
                    options.put(key, v);
                }
            }
            if (options.size() < 2) {
                fail++;
                errors.add("第 " + rowNo + " 行：选项少于 2 个");
                continue;
            }
            if (answer.isBlank() || !options.containsKey(answer)) {
                fail++;
                errors.add("第 " + rowNo + " 行：标准答案「" + answer + "」不在选项中");
                continue;
            }
            String fingerprint = content.replaceAll("\\s+", "") + "#" + String.join("|", options.values());
            if (!batchContents.add(fingerprint)) {
                duplicate++;
                errors.add("第 " + rowNo + " 行：与本批次前面的题目重复，已跳过");
                continue;
            }
            Long exist = questionMapper.selectCount(new LambdaQueryWrapper<Question>()
                    .eq(Question::getBankId, bankId)
                    .eq(Question::getContent, content));
            if (exist != null && exist > 0) {
                duplicate++;
                errors.add("第 " + rowNo + " 行：题库中已存在相同题干，已跳过");
                continue;
            }

            try {
                Long questionId = newRowTransaction().execute(status ->
                        insertQuestion(row, bankId, userId, filename, content, answer, options));
                if (questionId == null) {
                    throw new IllegalStateException("题目导入事务未返回题目 ID");
                }
                try {
                    knowledgeService.classify(questionId, userId);
                    aiClassified++;
                } catch (Exception ex) {
                    aiFailed++;
                    log.warn("AI 归类失败 questionId={}: {}", questionId, ex.getMessage());
                }
                success++;
            } catch (Exception e) {
                fail++;
                errors.add("第 " + rowNo + " 行：" + e.getMessage());
            }
        }

        task.setSuccessCount(success);
        task.setFailCount(fail);
        task.setDuplicateCount(duplicate);
        task.setStatus(fail == 0 ? "SUCCESS" : (success == 0 ? "FAILED" : "PARTIAL_SUCCESS"));
        task.setErrorMessage(errors.isEmpty() ? null : String.join("\n", errors.subList(0, Math.min(20, errors.size()))));
        task.setFinishedAt(LocalDateTime.now());
        taskMapper.updateById(task);

        Long count = questionMapper.selectCount(new LambdaQueryWrapper<Question>()
                .eq(Question::getBankId, bankId));
        bank.setQuestionCount(count == null ? 0 : count.intValue());
        bank.setUpdatedAt(LocalDateTime.now());
        bankMapper.updateById(bank);

        return new ImportResult(task.getId(), rows.size(), success, fail, duplicate, aiClassified, aiFailed, errors);
    }

    private TransactionTemplate newRowTransaction() {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return template;
    }

    private Long insertQuestion(Map<String, String> row, Long bankId, Long userId, String filename,
                                String content, String answer, Map<String, String> options) {
        Question q = new Question();
        q.setBankId(bankId);
        q.setContent(content);
        q.setQuestionType("SINGLE_CHOICE");
        q.setStandardAnswer(answer);
        q.setDifficulty(parseInt(value(row, "difficulty"), 3));
        q.setSource(value(row, "source").isBlank() ? filename : value(row, "source"));
        q.setCreatorId(userId);
        q.setStatus(1);
        q.setCreatedAt(LocalDateTime.now());
        q.setUpdatedAt(LocalDateTime.now());
        q.setDeleted(0);
        questionMapper.insert(q);

        int order = 0;
        for (Map.Entry<String, String> entry : options.entrySet()) {
            QuestionOption option = new QuestionOption();
            option.setQuestionId(q.getId());
            option.setOptionKey(entry.getKey());
            option.setOptionContent(entry.getValue());
            option.setSortOrder(order++);
            optionMapper.insert(option);
        }

        String explanation = value(row, "explanation");
        if (!explanation.isBlank()) {
            QuestionAnalysis analysis = new QuestionAnalysis();
            analysis.setQuestionId(q.getId());
            analysis.setCorrectExplanation(explanation);
            analysis.setOptionAnalysis("{}");
            analysis.setMemoryTips(value(row, "tips"));
            analysis.setModelName("import");
            analysis.setVersion(1);
            analysis.setCreatedAt(LocalDateTime.now());
            analysisMapper.insert(analysis);
        }
        return q.getId();
    }

    private List<Map<String, String>> readExcel(MultipartFile file) throws Exception {
        List<Map<String, String>> rows = new ArrayList<>();
        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            Sheet sheet = workbook.getSheetAt(0);
            DataFormatter formatter = new DataFormatter();
            Row header = sheet.getRow(sheet.getFirstRowNum());
            if (header == null) {
                return rows;
            }
            Map<Integer, String> colMap = new HashMap<>();
            for (Cell cell : header) {
                String name = formatter.formatCellValue(cell).trim();
                String field = mapHeader(name);
                if (field != null) {
                    colMap.put(cell.getColumnIndex(), field);
                }
            }
            if (!colMap.containsValue("content")) {
                throw new BizException("未找到「题干」列，请下载模板后填写");
            }
            for (int i = sheet.getFirstRowNum() + 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (row == null) {
                    continue;
                }
                Map<String, String> data = new HashMap<>();
                for (Map.Entry<Integer, String> e : colMap.entrySet()) {
                    Cell cell = row.getCell(e.getKey());
                    data.put(e.getValue(), cell == null ? "" : formatter.formatCellValue(cell).trim());
                }
                if (data.values().stream().allMatch(String::isBlank)) {
                    continue;
                }
                rows.add(data);
            }
        }
        return rows;
    }

    private List<Map<String, String>> readCsv(MultipartFile file) throws Exception {
        List<Map<String, String>> rows = new ArrayList<>();
        String text;
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            text = reader.lines().reduce("", (a, b) -> a + b + "\n");
        }
        if (text.contains("\uFFFD")) {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(file.getInputStream(), Charset.forName("GBK")))) {
                text = reader.lines().reduce("", (a, b) -> a + b + "\n");
            }
        }
        String[] lines = text.split("\\r?\\n");
        if (lines.length == 0) {
            return rows;
        }
        List<String> headerCells = splitCsvLine(lines[0]);
        Map<Integer, String> colMap = new HashMap<>();
        for (int i = 0; i < headerCells.size(); i++) {
            String field = mapHeader(headerCells.get(i));
            if (field != null) {
                colMap.put(i, field);
            }
        }
        if (!colMap.containsValue("content")) {
            throw new BizException("未找到「题干」列，请检查 CSV 表头");
        }
        for (int i = 1; i < lines.length; i++) {
            if (lines[i].isBlank()) {
                continue;
            }
            List<String> cells = splitCsvLine(lines[i]);
            Map<String, String> data = new HashMap<>();
            for (Map.Entry<Integer, String> e : colMap.entrySet()) {
                data.put(e.getValue(), e.getKey() < cells.size() ? cells.get(e.getKey()).trim() : "");
            }
            if (data.values().stream().allMatch(String::isBlank)) {
                continue;
            }
            rows.add(data);
        }
        return rows;
    }

    private List<String> splitCsvLine(String line) {
        List<String> cells = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    sb.append('"');
                    i++;
                } else {
                    quoted = !quoted;
                }
            } else if (ch == ',' && !quoted) {
                cells.add(sb.toString());
                sb.setLength(0);
            } else {
                sb.append(ch);
            }
        }
        cells.add(sb.toString());
        return cells;
    }

    private String mapHeader(String raw) {
        String h = raw.replace(" ", "").replace("*", "").trim();
        String lower = h.toLowerCase(Locale.ROOT);
        if (h.contains("题干") || h.contains("题目") || lower.equals("content") || lower.equals("question")) {
            return "content";
        }
        if (h.contains("解析")) {
            return "explanation";
        }
        if (h.contains("口诀") || h.contains("提示")) {
            return "tips";
        }
        if (h.contains("难度")) {
            return "difficulty";
        }
        if (h.contains("来源") || h.contains("出处")) {
            return "source";
        }
        if (h.equals("答案") || h.contains("正确答案") || h.contains("标准答案") || lower.equals("answer")) {
            return "answer";
        }
        if (h.matches("^[A-Fa-f]$")) {
            return h.toUpperCase(Locale.ROOT);
        }
        if (h.matches("^选项[A-Fa-f]$")) {
            return h.substring(2).toUpperCase(Locale.ROOT);
        }
        if (h.matches("^[A-Fa-f]选项$")) {
            return h.substring(0, 1).toUpperCase(Locale.ROOT);
        }
        if (h.matches("^[A-Fa-f]\\..*")) {
            return h.substring(0, 1).toUpperCase(Locale.ROOT);
        }
        return null;
    }

    private String value(Map<String, String> row, String key) {
        String v = row.get(key);
        return v == null ? "" : v.trim();
    }

    private int parseInt(String s, int def) {
        try {
            return s == null || s.isBlank() ? def : Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
