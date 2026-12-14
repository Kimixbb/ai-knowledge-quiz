package com.knowpoint.bank.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.knowpoint.bank.entity.QuestionBank;
import com.knowpoint.bank.entity.Subject;
import com.knowpoint.bank.mapper.QuestionBankMapper;
import com.knowpoint.bank.mapper.SubjectMapper;
import com.knowpoint.common.exception.BizException;
import com.knowpoint.common.result.PageResult;
import com.knowpoint.common.security.UserContext;
import com.knowpoint.question.entity.Question;
import com.knowpoint.question.mapper.QuestionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class BankService {

    private final QuestionBankMapper bankMapper;
    private final SubjectMapper subjectMapper;
    private final QuestionMapper questionMapper;

    public record BankVO(Long id, String name, String subject, String visibility, String description,
                         Integer questionCount, Long ownerId, String ownerName, LocalDateTime updatedAt) {
    }

    public PageResult<BankVO> list(String visibility, String keyword, int page, int size) {
        Long uid = UserContext.requireId();
        boolean admin = "ADMIN".equals(UserContext.role());
        LambdaQueryWrapper<QuestionBank> qw = new LambdaQueryWrapper<QuestionBank>()
                .eq(QuestionBank::getStatus, 1);
        if (visibility != null && !visibility.isBlank()) {
            qw.eq(QuestionBank::getVisibility, visibility.toUpperCase());
        }
        if (keyword != null && !keyword.isBlank()) {
            qw.like(QuestionBank::getName, keyword.trim());
        }
        if (!admin) {
            qw.and(w -> w.eq(QuestionBank::getVisibility, "PUBLIC").or().eq(QuestionBank::getOwnerId, uid));
        }
        qw.orderByDesc(QuestionBank::getUpdatedAt);
        Page<QuestionBank> p = bankMapper.selectPage(new Page<>(page, size), qw);

        Map<Long, String> subjectNames = subjectMapper.selectList(null).stream()
                .collect(Collectors.toMap(Subject::getId, Subject::getName));
        List<BankVO> vos = p.getRecords().stream()
                .map(b -> new BankVO(b.getId(), b.getName(), subjectNames.getOrDefault(b.getSubjectId(), "未分类"),
                        b.getVisibility(), b.getDescription(), b.getQuestionCount(), b.getOwnerId(),
                        b.getOwnerId() != null && b.getOwnerId().equals(uid) ? "我创建的" : "系统/他人",
                        b.getUpdatedAt()))
                .toList();
        return PageResult.of(vos, p.getTotal(), p.getCurrent(), p.getSize());
    }

    public QuestionBank requireReadable(Long bankId, Long userId) {
        QuestionBank bank = bankMapper.selectById(bankId);
        if (bank == null) {
            throw BizException.notFound("题库");
        }
        if (!canRead(bank, userId)) {
            throw BizException.forbidden("无权访问该私人题库");
        }
        return bank;
    }

    /**
     * 不抛异常的可见性判断，供列表/统计过滤使用。
     */
    public boolean canRead(Long bankId, Long userId) {
        return canRead(bankMapper.selectById(bankId), userId);
    }

    private boolean canRead(QuestionBank bank, Long userId) {
        if (bank == null) {
            return false;
        }
        if ("PUBLIC".equalsIgnoreCase(bank.getVisibility())) {
            return true;
        }
        if (userId == null) {
            return false;
        }
        return userId.equals(bank.getOwnerId()) || "ADMIN".equals(UserContext.role());
    }

    @Transactional
    public BankVO create(String name, Long subjectId, String description, String visibility) {
        Long uid = UserContext.requireId();
        QuestionBank bank = new QuestionBank();
        bank.setName(name);
        bank.setSubjectId(subjectId);
        bank.setOwnerId(uid);
        bank.setVisibility(visibility == null ? "PRIVATE" : visibility.toUpperCase());
        bank.setDescription(description);
        bank.setStatus(1);
        bank.setQuestionCount(0);
        bank.setCreatedAt(LocalDateTime.now());
        bank.setUpdatedAt(LocalDateTime.now());
        bank.setDeleted(0);
        bankMapper.insert(bank);
        return toVO(bank);
    }

    @Transactional
    public BankVO update(Long id, String name, String description, String visibility) {
        QuestionBank bank = requireOwned(id);
        if (name != null) {
            bank.setName(name);
        }
        if (description != null) {
            bank.setDescription(description);
        }
        if (visibility != null) {
            bank.setVisibility(visibility.toUpperCase());
        }
        bank.setUpdatedAt(LocalDateTime.now());
        bankMapper.updateById(bank);
        return toVO(bank);
    }

    @Transactional
    public void delete(Long id) {
        requireOwned(id);
        bankMapper.deleteById(id);
    }

    public QuestionBank requireManage(Long bankId, Long userId) {
        QuestionBank bank = bankMapper.selectById(bankId);
        if (bank == null) {
            throw BizException.notFound("题库");
        }
        boolean admin = "ADMIN".equals(UserContext.role());
        if ("PUBLIC".equals(bank.getVisibility()) && !admin) {
            throw BizException.forbidden("公共题库只能由管理员维护");
        }
        if (!admin && !userId.equals(bank.getOwnerId())) {
            throw BizException.forbidden("无权维护该题库");
        }
        return bank;
    }

    public QuestionBank requireOwned(Long id) {
        QuestionBank bank = bankMapper.selectById(id);
        if (bank == null) {
            throw BizException.notFound("题库");
        }
        Long uid = UserContext.requireId();
        if (!uid.equals(bank.getOwnerId()) && !"ADMIN".equals(UserContext.role())) {
            throw BizException.forbidden("只有题库创建者可以执行该操作");
        }
        return bank;
    }

    public BankVO toVO(QuestionBank bank) {
        Subject subject = subjectMapper.selectById(bank.getSubjectId());
        Long count = questionMapper.selectCount(new LambdaQueryWrapper<Question>()
                .eq(Question::getBankId, bank.getId()));
        return new BankVO(bank.getId(), bank.getName(), subject == null ? "未分类" : subject.getName(),
                bank.getVisibility(), bank.getDescription(), count == null ? 0 : count.intValue(),
                bank.getOwnerId(), "创建者#" + bank.getOwnerId(), bank.getUpdatedAt());
    }

    public List<Subject> subjects() {
        return subjectMapper.selectList(new LambdaQueryWrapper<Subject>().orderByAsc(Subject::getId));
    }

    public Subject createSubject(String name, String description) {
        Subject s = new Subject();
        s.setName(name);
        s.setDescription(description);
        s.setStatus(1);
        s.setCreatedAt(LocalDateTime.now());
        subjectMapper.insert(s);
        return s;
    }
}
