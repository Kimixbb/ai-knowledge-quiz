package com.knowpoint.question.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record QuestionCreateReq(
        @NotNull Long bankId,
        @NotBlank String content,
        @NotEmpty @Valid List<OptionReq> options,
        @NotBlank String answer,
        Integer difficulty,
        String source) {

    public record OptionReq(@NotBlank String key, @NotBlank String content) {
    }
}
