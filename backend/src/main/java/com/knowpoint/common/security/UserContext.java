package com.knowpoint.common.security;

import lombok.Getter;

/**
 * 当前请求登录用户上下文（由 JwtAuthFilter 写入，请求结束清理）。
 */
public final class UserContext {

    private static final ThreadLocal<CurrentUser> HOLDER = new ThreadLocal<>();

    private UserContext() {
    }

    public static void set(Long id, String username, String role) {
        HOLDER.set(new CurrentUser(id, username, role));
    }

    public static CurrentUser get() {
        return HOLDER.get();
    }

    public static Long id() {
        CurrentUser u = HOLDER.get();
        return u == null ? null : u.getId();
    }

    public static Long requireId() {
        CurrentUser u = HOLDER.get();
        if (u == null) {
            throw new IllegalStateException("未登录");
        }
        return u.getId();
    }

    public static String role() {
        CurrentUser u = HOLDER.get();
        return u == null ? null : u.getRole();
    }

    public static void clear() {
        HOLDER.remove();
    }

    @Getter
    public static final class CurrentUser {
        private final Long id;
        private final String username;
        private final String role;

        public CurrentUser(Long id, String username, String role) {
            this.id = id;
            this.username = username;
            this.role = role;
        }
    }
}
