package com.knowpoint.bank.controller;

import com.knowpoint.bank.entity.Subject;
import com.knowpoint.bank.service.BankService;
import com.knowpoint.common.result.PageResult;
import com.knowpoint.common.result.Result;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class BankController {

    private final BankService bankService;

    public record BankReq(@NotBlank String name, Long subjectId, String description, String visibility) {
    }

    public record SubjectReq(@NotBlank String name, String description) {
    }

    @GetMapping("/banks")
    public Result<PageResult<BankService.BankVO>> list(@RequestParam(required = false) String visibility,
                                                       @RequestParam(required = false) String keyword,
                                                       @RequestParam(defaultValue = "1") int page,
                                                       @RequestParam(defaultValue = "12") int size) {
        return Result.ok(bankService.list(visibility, keyword, page, size));
    }

    @GetMapping("/banks/{id}")
    public Result<BankService.BankVO> detail(@PathVariable Long id) {
        return Result.ok(bankService.toVO(bankService.requireReadable(id, com.knowpoint.common.security.UserContext.requireId())));
    }

    @PostMapping("/banks")
    public Result<BankService.BankVO> create(@Valid @RequestBody BankReq req) {
        return Result.ok(bankService.create(req.name(), req.subjectId(), req.description(), req.visibility()));
    }

    @PutMapping("/banks/{id}")
    public Result<BankService.BankVO> update(@PathVariable Long id, @RequestBody BankReq req) {
        return Result.ok(bankService.update(id, req.name(), req.description(), req.visibility()));
    }

    @DeleteMapping("/banks/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        bankService.delete(id);
        return Result.ok();
    }

    @GetMapping("/subjects")
    public Result<List<Subject>> subjects() {
        return Result.ok(bankService.subjects());
    }

    @PostMapping("/subjects")
    public Result<Subject> createSubject(@Valid @RequestBody SubjectReq req) {
        return Result.ok(bankService.createSubject(req.name(), req.description()));
    }
}
