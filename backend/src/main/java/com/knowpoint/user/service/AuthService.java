package com.knowpoint.user.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.knowpoint.common.exception.BizException;
import com.knowpoint.common.security.JwtUtil;
import com.knowpoint.common.security.UserContext;
import com.knowpoint.user.dto.UserVO;
import com.knowpoint.user.entity.User;
import com.knowpoint.user.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;

    @Transactional
    public Map<String, Object> register(String username, String rawPassword, String email) {
        Long exists = userMapper.selectCount(new LambdaQueryWrapper<User>().eq(User::getUsername, username));
        if (exists != null && exists > 0) {
            throw new BizException("用户名已被占用");
        }
        User user = new User();
        user.setUsername(username.trim());
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setEmail(email);
        user.setRole("USER");
        user.setStatus(1);
        user.setCreatedAt(LocalDateTime.now());
        user.setUpdatedAt(LocalDateTime.now());
        userMapper.insert(user);
        return tokenResponse(user);
    }

    public Map<String, Object> login(String username, String rawPassword) {
        User user = userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getUsername, username));
        if (user == null || !passwordEncoder.matches(rawPassword, user.getPassword())) {
            throw new BizException(401, "用户名或密码错误");
        }
        if (user.getStatus() != null && user.getStatus() == 0) {
            throw new BizException(403, "账号已被禁用");
        }
        return tokenResponse(user);
    }

    public UserVO me() {
        Long uid = UserContext.id();
        if (uid == null) {
            throw new BizException(401, "未登录");
        }
        User user = userMapper.selectById(uid);
        if (user == null) {
            throw new BizException(401, "用户不存在");
        }
        return UserVO.of(user);
    }

    @Transactional
    public UserVO updateProfile(String email, String avatar) {
        User user = userMapper.selectById(UserContext.requireId());
        if (user == null) {
            throw new BizException(401, "用户不存在");
        }
        if (email != null) {
            user.setEmail(email);
        }
        if (avatar != null) {
            user.setAvatar(avatar);
        }
        user.setUpdatedAt(LocalDateTime.now());
        userMapper.updateById(user);
        return UserVO.of(user);
    }

    @Transactional
    public void changePassword(String oldPassword, String newPassword) {
        User user = userMapper.selectById(UserContext.requireId());
        if (user == null || !passwordEncoder.matches(oldPassword, user.getPassword())) {
            throw new BizException("原密码不正确");
        }
        user.setPassword(passwordEncoder.encode(newPassword));
        user.setUpdatedAt(LocalDateTime.now());
        userMapper.updateById(user);
    }

    private Map<String, Object> tokenResponse(User user) {
        String token = jwtUtil.generate(user.getId(), user.getUsername(), user.getRole());
        return Map.of("token", token, "user", UserVO.of(user));
    }
}
