-- 知点 AI 数据库建表脚本（H2/MySQL 双兼容版本，用于本地开发）
-- 生产环境 MySQL 8 请执行 docs/sql/schema-mysql.sql

CREATE TABLE IF NOT EXISTS user (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    username    VARCHAR(50)  NOT NULL,
    password    VARCHAR(255) NOT NULL,
    email       VARCHAR(100),
    avatar      VARCHAR(500),
    role        VARCHAR(20)  DEFAULT 'USER',
    status      TINYINT      DEFAULT 1,
    created_at  DATETIME     DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME     DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_user_username ON user (username);
CREATE UNIQUE INDEX IF NOT EXISTS uk_user_email ON user (email);

CREATE TABLE IF NOT EXISTS subject (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    name        VARCHAR(100) NOT NULL,
    description TEXT,
    status      TINYINT DEFAULT 1,
    created_at  DATETIME DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS question_bank (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    name           VARCHAR(200) NOT NULL,
    subject_id     BIGINT       NOT NULL,
    owner_id       BIGINT,
    visibility     VARCHAR(20)  DEFAULT 'PRIVATE',
    description    TEXT,
    status         TINYINT      DEFAULT 1,
    question_count INT          DEFAULT 0,
    created_at     DATETIME     DEFAULT CURRENT_TIMESTAMP,
    updated_at     DATETIME     DEFAULT CURRENT_TIMESTAMP,
    deleted        TINYINT      DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_bank_subject ON question_bank (subject_id);
CREATE INDEX IF NOT EXISTS idx_bank_owner ON question_bank (owner_id);

CREATE TABLE IF NOT EXISTS question (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    bank_id         BIGINT       NOT NULL,
    content         TEXT         NOT NULL,
    question_type   VARCHAR(20)  DEFAULT 'SINGLE_CHOICE',
    standard_answer VARCHAR(10)  NOT NULL,
    difficulty      TINYINT      DEFAULT 3,
    source          VARCHAR(500),
    creator_id      BIGINT,
    status          TINYINT      DEFAULT 1,
    created_at      DATETIME     DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME     DEFAULT CURRENT_TIMESTAMP,
    deleted         TINYINT      DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_question_bank ON question (bank_id);

CREATE TABLE IF NOT EXISTS question_option (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    question_id    BIGINT      NOT NULL,
    option_key     VARCHAR(10) NOT NULL,
    option_content TEXT        NOT NULL,
    sort_order     INT         DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_option_question ON question_option (question_id);

CREATE TABLE IF NOT EXISTS knowledge_point (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    subject_id  BIGINT       NOT NULL,
    parent_id   BIGINT,
    name        VARCHAR(200) NOT NULL,
    description TEXT,
    level       INT          DEFAULT 1,
    source_type VARCHAR(20)  DEFAULT 'MANUAL',
    exam_weight INT          DEFAULT 3,
    status      TINYINT      DEFAULT 1,
    created_at  DATETIME     DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_kp_subject ON knowledge_point (subject_id);
CREATE INDEX IF NOT EXISTS idx_kp_parent ON knowledge_point (parent_id);

CREATE TABLE IF NOT EXISTS question_knowledge (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    question_id  BIGINT NOT NULL,
    knowledge_id BIGINT NOT NULL,
    confidence   DECIMAL(5,2) DEFAULT 1.00,
    is_primary   TINYINT DEFAULT 0
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_qk ON question_knowledge (question_id, knowledge_id);
CREATE INDEX IF NOT EXISTS idx_qk_knowledge ON question_knowledge (knowledge_id);

CREATE TABLE IF NOT EXISTS question_analysis (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    question_id         BIGINT NOT NULL,
    correct_explanation TEXT,
    option_analysis     TEXT,
    memory_tips         TEXT,
    model_name          VARCHAR(100),
    version             INT DEFAULT 1,
    created_at          DATETIME DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_analysis_question ON question_analysis (question_id);

CREATE TABLE IF NOT EXISTS import_task (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id         BIGINT,
    bank_id         BIGINT,
    file_name       VARCHAR(255),
    total_count     INT DEFAULT 0,
    success_count   INT DEFAULT 0,
    fail_count      INT DEFAULT 0,
    duplicate_count INT DEFAULT 0,
    status          VARCHAR(30) DEFAULT 'PENDING',
    error_message   TEXT,
    created_at      DATETIME DEFAULT CURRENT_TIMESTAMP,
    finished_at     DATETIME
);

CREATE TABLE IF NOT EXISTS answer_record (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id          BIGINT NOT NULL,
    question_id      BIGINT NOT NULL,
    session_id       VARCHAR(64),
    selected_answer  VARCHAR(10),
    standard_answer  VARCHAR(10),
    is_correct       TINYINT DEFAULT 0,
    duration_seconds INT DEFAULT 0,
    practice_mode    VARCHAR(30),
    answered_at      DATETIME DEFAULT CURRENT_TIMESTAMP
);

DELETE FROM answer_record
WHERE session_id IS NOT NULL
  AND id NOT IN (
      SELECT id FROM (
          SELECT MIN(id) AS id
          FROM answer_record
          WHERE session_id IS NOT NULL
          GROUP BY session_id, question_id
      ) first_answer
  );

CREATE UNIQUE INDEX IF NOT EXISTS uk_answer_session_question ON answer_record (session_id, question_id);
CREATE INDEX IF NOT EXISTS idx_answer_user ON answer_record (user_id);
CREATE INDEX IF NOT EXISTS idx_answer_question ON answer_record (question_id);
CREATE INDEX IF NOT EXISTS idx_answer_time ON answer_record (answered_at);

CREATE TABLE IF NOT EXISTS user_knowledge (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id          BIGINT NOT NULL,
    knowledge_id     BIGINT NOT NULL,
    total_count      INT DEFAULT 0,
    correct_count    INT DEFAULT 0,
    mastery_score    DECIMAL(5,2) DEFAULT 0,
    mastery_status   VARCHAR(20) DEFAULT 'WEAK',
    last_practice_at DATETIME,
    updated_at       DATETIME DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_user_knowledge ON user_knowledge (user_id, knowledge_id);

CREATE TABLE IF NOT EXISTS wrong_question (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id       BIGINT NOT NULL,
    question_id   BIGINT NOT NULL,
    wrong_count   INT DEFAULT 1,
    last_wrong_at DATETIME,
    is_mastered   TINYINT DEFAULT 0
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_wrong ON wrong_question (user_id, question_id);

CREATE TABLE IF NOT EXISTS favorite_question (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT NOT NULL,
    question_id BIGINT NOT NULL,
    created_at  DATETIME DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_favorite ON favorite_question (user_id, question_id);

CREATE TABLE IF NOT EXISTS ai_task (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id       BIGINT,
    task_type     VARCHAR(50),
    related_id    BIGINT,
    status        VARCHAR(30) DEFAULT 'PENDING',
    result        TEXT,
    error_message TEXT,
    created_at    DATETIME DEFAULT CURRENT_TIMESTAMP,
    finished_at   DATETIME
);

CREATE TABLE IF NOT EXISTS ai_chat_session (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT NOT NULL,
    question_id BIGINT,
    title       VARCHAR(200),
    created_at  DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS ai_chat_message (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    session_id   BIGINT NOT NULL,
    role         VARCHAR(20) NOT NULL,
    content      TEXT NOT NULL,
    question_id  BIGINT,
    knowledge_id BIGINT,
    token_count  INT DEFAULT 0,
    created_at   DATETIME DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_chat_msg_session ON ai_chat_message (session_id);

CREATE TABLE IF NOT EXISTS recommendation_record (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id      BIGINT NOT NULL,
    question_id  BIGINT NOT NULL,
    knowledge_id BIGINT,
    reason       VARCHAR(500),
    priority     DECIMAL(8,2) DEFAULT 0,
    status       VARCHAR(20) DEFAULT 'PENDING',
    batch_no     VARCHAR(64),
    created_at   DATETIME DEFAULT CURRENT_TIMESTAMP,
    completed_at DATETIME
);

CREATE INDEX IF NOT EXISTS idx_recommend_user ON recommendation_record (user_id, batch_no);

CREATE TABLE IF NOT EXISTS study_plan (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id        BIGINT NOT NULL,
    plan_date      DATE,
    target_count   INT DEFAULT 20,
    finished_count INT DEFAULT 0,
    created_at     DATETIME DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS exam_record (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id          BIGINT NOT NULL,
    bank_id          BIGINT,
    total_count      INT DEFAULT 0,
    correct_count    INT DEFAULT 0,
    score            INT DEFAULT 0,
    passed           TINYINT DEFAULT 0,
    duration_seconds INT DEFAULT 0,
    started_at       DATETIME,
    finished_at      DATETIME,
    detail           TEXT
);

CREATE INDEX IF NOT EXISTS idx_exam_user ON exam_record (user_id, finished_at);


CREATE TABLE IF NOT EXISTS practice_session (
    id             VARCHAR(64) PRIMARY KEY,
    user_id        BIGINT      NOT NULL,
    mode           VARCHAR(30) NOT NULL,
    bank_id        BIGINT,
    knowledge_id   BIGINT,
    total_count    INT         NOT NULL,
    created_at     DATETIME    DEFAULT CURRENT_TIMESTAMP,
    last_access_at DATETIME    DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_practice_session_user ON practice_session (user_id, last_access_at);

CREATE TABLE IF NOT EXISTS practice_session_question (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    session_id     VARCHAR(64) NOT NULL,
    question_id    BIGINT      NOT NULL,
    question_order INT         NOT NULL
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_practice_session_question
    ON practice_session_question (session_id, question_id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_practice_session_order
    ON practice_session_question (session_id, question_order);
