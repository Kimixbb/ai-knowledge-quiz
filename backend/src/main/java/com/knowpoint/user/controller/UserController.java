package com.knowpoint.user.controller;

import com.knowpoint.common.result.Result;
import com.knowpoint.user.dto.UserVO;
import com.knowpoint.user.service.AuthService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserController {

    private final AuthService authService;

    public record ProfileReq(@Email String email, String avatar) {
    }

    public record PasswordReq(@NotBlank String oldPassword,
                              @NotBlank @Size(min = 6, max = 32) String newPassword) {
    }

    @PutMapping("/me")
    public Result<UserVO> update(@Valid @RequestBody ProfileReq req) {
        return Result.ok(authService.updateProfile(req.email(), req.avatar()));
    }

    @PutMapping("/password")
    public Result<Void> password(@Valid @RequestBody PasswordReq req) {
        authService.changePassword(req.oldPassword(), req.newPassword());
        return Result.ok();
    }
}
