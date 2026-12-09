package com.knowpoint.user.dto;

import com.knowpoint.user.entity.User;

public record UserVO(Long id, String username, String email, String avatar, String role) {

    public static UserVO of(User u) {
        return new UserVO(u.getId(), u.getUsername(), u.getEmail(), u.getAvatar(), u.getRole());
    }
}
