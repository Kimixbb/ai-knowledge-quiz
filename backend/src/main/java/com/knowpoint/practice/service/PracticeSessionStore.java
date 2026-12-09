package com.knowpoint.practice.service;

import lombok.Getter;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 练习会话缓存。会话只保存题目顺序，答题结果全部落库，
 * 因此重启后「历史答题记录」不受影响，仅进行中的会话会失效。
 */
@Component
public class PracticeSessionStore {

    private static final int MAX_SESSIONS = 5000;
    private final Map<String, SessionState> sessions = new ConcurrentHashMap<>();

    @Getter
    public static class SessionState {
        private final String id;
        private final Long userId;
        private final String mode;
        private final Long bankId;
        private final Long knowledgeId;
        private final List<Long> questionIds;
        private volatile long lastAccess;

        public SessionState(String id, Long userId, String mode, Long bankId, Long knowledgeId, List<Long> questionIds) {
            this.id = id;
            this.userId = userId;
            this.mode = mode;
            this.bankId = bankId;
            this.knowledgeId = knowledgeId;
            this.questionIds = questionIds;
            this.lastAccess = System.currentTimeMillis();
        }

        public void touch() {
            this.lastAccess = System.currentTimeMillis();
        }
    }

    public SessionState create(Long userId, String mode, Long bankId, Long knowledgeId, List<Long> questionIds) {
        if (sessions.size() > MAX_SESSIONS) {
            sessions.entrySet().removeIf(e -> System.currentTimeMillis() - e.getValue().getLastAccess() > 3 * 3600_000L);
        }
        String id = UUID.randomUUID().toString().replace("-", "");
        SessionState state = new SessionState(id, userId, mode, bankId, knowledgeId, questionIds);
        sessions.put(id, state);
        return state;
    }

    public SessionState get(String id) {
        SessionState state = sessions.get(id);
        if (state != null) {
            state.touch();
        }
        return state;
    }

    public void remove(String id) {
        sessions.remove(id);
    }
}
