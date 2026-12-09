-- =============================================================
-- 知点 AI · 智能刷题助手 —— MySQL 8 生产建库脚本
-- 使用方式：
--   mysql -u root -p < docs/sql/schema-mysql.sql
-- 说明：
--   1. 本地开发默认使用 H2（MODE=MySQL），表结构与本文保持一致；
--   2. 首次启动会由 SeedDataLoader 自动灌入示例题库；
--   3. 若使用 MySQL，请设置 spring.profiles.active=mysql 并提供 MYSQL_PASSWORD。
-- =============================================================

CREATE DATABASE IF NOT EXISTS knowpoint_ai
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_unicode_ci;

USE knowpoint_ai;

-- 1. 用户 -----------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `user` (
    `id`         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `username`   VARCHAR(50)  NOT NULL COMMENT '用户名',
    `password`   VARCHAR(255) NOT NULL COMMENT 'BCrypt 加密密码',
    `email`      VARCHAR(100) DEFAULT NULL COMMENT '邮箱',
    `avatar`     VARCHAR(500) DEFAULT NULL COMMENT '头像地址',
    `role`       VARCHAR(20)  DEFAULT 'USER' COMMENT 'USER / ADMIN',
    `status`     TINYINT      DEFAULT 1 COMMENT '1 正常 0 禁用',
    `created_at` DATETIME     DEFAULT CURRENT_TIMESTAMP,
    `updated_at` DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_username` (`username`),
    UNIQUE KEY `uk_user_email` (`email`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='用户表';

-- 2. 学科 -----------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `subject` (
    `id`          BIGINT       NOT NULL AUTO_INCREMENT,
    `name`        VARCHAR(100) NOT NULL COMMENT '学科名称，如驾考科目一',
    `description` TEXT,
    `status`      TINYINT  DEFAULT 1,
    `created_at`  DATETIME DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='学科表';

-- 3. 题库 -----------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `question_bank` (
    `id`             BIGINT       NOT NULL AUTO_INCREMENT,
    `name`           VARCHAR(200) NOT NULL,
    `subject_id`     BIGINT       NOT NULL,
    `owner_id`       BIGINT       DEFAULT NULL COMMENT '创建者，公共题库为管理员',
    `visibility`     VARCHAR(20)  DEFAULT 'PRIVATE' COMMENT 'PUBLIC / PRIVATE',
    `description`    TEXT,
    `status`         TINYINT      DEFAULT 1,
    `question_count` INT          DEFAULT 0 COMMENT '冗余字段，便于列表展示',
    `created_at`     DATETIME     DEFAULT CURRENT_TIMESTAMP,
    `updated_at`     DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `deleted`        TINYINT      DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (`id`),
    KEY `idx_bank_subject` (`subject_id`),
    KEY `idx_bank_owner` (`owner_id`),
    KEY `idx_bank_visibility` (`visibility`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='题库表，公共题库与个人题库靠 visibility 区分';

-- 4. 题目 -----------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `question` (
    `id`              BIGINT       NOT NULL AUTO_INCREMENT,
    `bank_id`         BIGINT       NOT NULL,
    `content`         TEXT         NOT NULL COMMENT '题干',
    `question_type`   VARCHAR(20)  DEFAULT 'SINGLE_CHOICE' COMMENT '统一为单选，判断题转两个选项',
    `standard_answer` VARCHAR(10)  NOT NULL COMMENT '标准答案，对应 option_key',
    `difficulty`      TINYINT      DEFAULT 3 COMMENT '1-5',
    `source`          VARCHAR(500) DEFAULT NULL COMMENT '题目来源/版权说明',
    `creator_id`      BIGINT       DEFAULT NULL,
    `status`          TINYINT      DEFAULT 1,
    `created_at`      DATETIME     DEFAULT CURRENT_TIMESTAMP,
    `updated_at`      DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `deleted`         TINYINT      DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_question_bank` (`bank_id`),
    KEY `idx_question_status` (`status`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='题目表';

-- 5. 选项 -----------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `question_option` (
    `id`             BIGINT      NOT NULL AUTO_INCREMENT,
    `question_id`    BIGINT      NOT NULL,
    `option_key`     VARCHAR(10) NOT NULL COMMENT 'A/B/C/D...',
    `option_content` TEXT        NOT NULL,
    `sort_order`     INT         DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_option_question` (`question_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='选项表，选项数量不写死，支持 2-6 个';

-- 6. 知识点 ---------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `knowledge_point` (
    `id`          BIGINT       NOT NULL AUTO_INCREMENT,
    `subject_id`  BIGINT       NOT NULL,
    `parent_id`   BIGINT       DEFAULT NULL COMMENT 'NULL 为一级知识点',
    `name`        VARCHAR(200) NOT NULL,
    `description` TEXT,
    `level`       INT          DEFAULT 1,
    `source_type` VARCHAR(20)  DEFAULT 'MANUAL' COMMENT 'AI / MANUAL',
    `exam_weight` INT          DEFAULT 3 COMMENT '考纲权重 1-5',
    `status`      TINYINT      DEFAULT 1,
    `created_at`  DATETIME     DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_kp_subject` (`subject_id`),
    KEY `idx_kp_parent` (`parent_id`),
    KEY `idx_kp_name` (`name`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='知识点表（树形结构）';

-- 7. 题目-知识点关联 ------------------------------------------------------
CREATE TABLE IF NOT EXISTS `question_knowledge` (
    `id`           BIGINT NOT NULL AUTO_INCREMENT,
    `question_id`  BIGINT NOT NULL,
    `knowledge_id` BIGINT NOT NULL,
    `confidence`   DECIMAL(5, 2) DEFAULT 1.00 COMMENT 'AI 归类置信度',
    `is_primary`   TINYINT       DEFAULT 0 COMMENT '1 主知识点',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_qk` (`question_id`, `knowledge_id`),
    KEY `idx_qk_knowledge` (`knowledge_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='一题多知识点';

-- 8. 题目解析 -------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `question_analysis` (
    `id`                  BIGINT NOT NULL AUTO_INCREMENT,
    `question_id`         BIGINT NOT NULL,
    `correct_explanation` TEXT COMMENT '正确答案解析',
    `option_analysis`     TEXT COMMENT 'JSON: {"A":"...","B":"..."}',
    `memory_tips`         TEXT COMMENT '口诀/易错提示',
    `model_name`          VARCHAR(100) DEFAULT NULL,
    `version`             INT          DEFAULT 1,
    `created_at`          DATETIME     DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_analysis_question` (`question_id`, `version`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='AI 解析，与题目分离存储、支持多版本';

-- 9. 导入任务 -------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `import_task` (
    `id`              BIGINT NOT NULL AUTO_INCREMENT,
    `user_id`         BIGINT,
    `bank_id`         BIGINT,
    `file_name`       VARCHAR(255),
    `total_count`     INT DEFAULT 0,
    `success_count`   INT DEFAULT 0,
    `fail_count`      INT DEFAULT 0,
    `duplicate_count` INT DEFAULT 0,
    `status`          VARCHAR(30) DEFAULT 'PENDING' COMMENT 'PENDING/PROCESSING/SUCCESS/PARTIAL_SUCCESS/FAILED',
    `error_message`   TEXT,
    `created_at`      DATETIME DEFAULT CURRENT_TIMESTAMP,
    `finished_at`     DATETIME,
    PRIMARY KEY (`id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='导入批次与报告';

-- 10. 答题记录 ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `answer_record` (
    `id`               BIGINT NOT NULL AUTO_INCREMENT,
    `user_id`          BIGINT NOT NULL,
    `question_id`      BIGINT NOT NULL,
    `session_id`       VARCHAR(64) DEFAULT NULL COMMENT '练习会话，用于交卷统计',
    `selected_answer`  VARCHAR(10),
    `standard_answer`  VARCHAR(10) COMMENT '作答时的标准答案快照',
    `is_correct`       TINYINT DEFAULT 0,
    `duration_seconds` INT     DEFAULT 0,
    `practice_mode`    VARCHAR(30),
    `answered_at`      DATETIME DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_answer_session_question` (`session_id`, `question_id`),
    KEY `idx_answer_user` (`user_id`, `answered_at`),
    KEY `idx_answer_question` (`question_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='每个会话题目保留首次作答';

-- 11. 用户知识点掌握 ------------------------------------------------------
CREATE TABLE IF NOT EXISTS `user_knowledge` (
    `id`               BIGINT NOT NULL AUTO_INCREMENT,
    `user_id`          BIGINT NOT NULL,
    `knowledge_id`     BIGINT NOT NULL,
    `total_count`      INT DEFAULT 0,
    `correct_count`    INT DEFAULT 0,
    `mastery_score`    DECIMAL(5, 2) DEFAULT 0.00,
    `mastery_status`   VARCHAR(20) DEFAULT 'WEAK' COMMENT 'WEAK/CONSOLIDATING/MASTERED',
    `last_practice_at` DATETIME,
    `updated_at`       DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_knowledge` (`user_id`, `knowledge_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='一个用户一个知识点一条当前状态';

-- 12. 错题本 --------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `wrong_question` (
    `id`            BIGINT NOT NULL AUTO_INCREMENT,
    `user_id`       BIGINT NOT NULL,
    `question_id`   BIGINT NOT NULL,
    `wrong_count`   INT DEFAULT 1,
    `last_wrong_at` DATETIME,
    `is_mastered`   TINYINT DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_wrong` (`user_id`, `question_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='错题集合，与答题记录分离';

-- 13. 收藏 ----------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `favorite_question` (
    `id`          BIGINT NOT NULL AUTO_INCREMENT,
    `user_id`     BIGINT NOT NULL,
    `question_id` BIGINT NOT NULL,
    `created_at`  DATETIME DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_favorite` (`user_id`, `question_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='题目收藏';

-- 14. AI 异步任务 ---------------------------------------------------------
CREATE TABLE IF NOT EXISTS `ai_task` (
    `id`            BIGINT NOT NULL AUTO_INCREMENT,
    `user_id`       BIGINT,
    `task_type`     VARCHAR(50) COMMENT 'classify / explain / similar',
    `related_id`    BIGINT,
    `status`        VARCHAR(30) DEFAULT 'PENDING',
    `result`        TEXT,
    `error_message` TEXT,
    `created_at`    DATETIME DEFAULT CURRENT_TIMESTAMP,
    `finished_at`   DATETIME,
    PRIMARY KEY (`id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='批量 AI 任务与成本统计';

-- 15. AI 会话 -------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `ai_chat_session` (
    `id`          BIGINT NOT NULL AUTO_INCREMENT,
    `user_id`     BIGINT NOT NULL,
    `question_id` BIGINT,
    `title`       VARCHAR(200),
    `created_at`  DATETIME DEFAULT CURRENT_TIMESTAMP,
    `updated_at`  DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_chat_session_user` (`user_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='题目追问会话';

-- 16. AI 消息 -------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `ai_chat_message` (
    `id`           BIGINT NOT NULL AUTO_INCREMENT,
    `session_id`   BIGINT NOT NULL,
    `role`         VARCHAR(20) NOT NULL COMMENT 'user / assistant',
    `content`      TEXT        NOT NULL,
    `question_id`  BIGINT,
    `knowledge_id` BIGINT,
    `token_count`  INT DEFAULT 0,
    `created_at`   DATETIME DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_chat_msg_session` (`session_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='会话消息';

-- 17. 推荐记录 ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `recommendation_record` (
    `id`           BIGINT NOT NULL AUTO_INCREMENT,
    `user_id`      BIGINT NOT NULL,
    `question_id`  BIGINT NOT NULL,
    `knowledge_id` BIGINT,
    `reason`       VARCHAR(500) COMMENT '给用户看的推荐理由',
    `priority`     DECIMAL(8, 2) DEFAULT 0,
    `status`       VARCHAR(20) DEFAULT 'PENDING',
    `batch_no`     VARCHAR(64) COMMENT '同一次推荐批次，用于去重',
    `created_at`   DATETIME DEFAULT CURRENT_TIMESTAMP,
    `completed_at` DATETIME,
    PRIMARY KEY (`id`),
    KEY `idx_recommend_user` (`user_id`, `batch_no`),
    KEY `idx_recommend_status` (`status`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='推荐结果与反馈';

-- 18. 学习计划 ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `study_plan` (
    `id`             BIGINT NOT NULL AUTO_INCREMENT,
    `user_id`        BIGINT NOT NULL,
    `plan_date`      DATE,
    `target_count`   INT DEFAULT 20,
    `finished_count` INT DEFAULT 0,
    `created_at`     DATETIME DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_plan_user_date` (`user_id`, `plan_date`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='每日学习目标';

-- 19. 模拟考试记录 --------------------------------------------------------
CREATE TABLE IF NOT EXISTS `exam_record` (
    `id`               BIGINT NOT NULL AUTO_INCREMENT,
    `user_id`          BIGINT NOT NULL,
    `bank_id`          BIGINT,
    `total_count`      INT DEFAULT 0,
    `correct_count`    INT DEFAULT 0,
    `score`            INT DEFAULT 0 COMMENT '百分制',
    `passed`           TINYINT DEFAULT 0 COMMENT '90 分及格',
    `duration_seconds` INT DEFAULT 0,
    `started_at`       DATETIME,
    `finished_at`      DATETIME,
    `detail`           TEXT COMMENT 'JSON：每题作答明细',
    PRIMARY KEY (`id`),
    KEY `idx_exam_user` (`user_id`, `finished_at`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='模拟考试成绩';


-- 20. 练习会话 ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `practice_session` (
    `id`             VARCHAR(64) NOT NULL,
    `user_id`        BIGINT NOT NULL,
    `mode`           VARCHAR(30) NOT NULL,
    `bank_id`        BIGINT DEFAULT NULL,
    `knowledge_id`   BIGINT DEFAULT NULL,
    `total_count`    INT NOT NULL,
    `created_at`     DATETIME DEFAULT CURRENT_TIMESTAMP,
    `last_access_at` DATETIME DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_practice_session_user` (`user_id`, `last_access_at`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='持久化练习会话';

-- 21. 练习会话题目 --------------------------------------------------------
CREATE TABLE IF NOT EXISTS `practice_session_question` (
    `id`             BIGINT NOT NULL AUTO_INCREMENT,
    `session_id`     VARCHAR(64) NOT NULL,
    `question_id`    BIGINT NOT NULL,
    `question_order` INT NOT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_practice_session_question` (`session_id`, `question_id`),
    UNIQUE KEY `uk_practice_session_order` (`session_id`, `question_order`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='练习题目顺序与未答状态';
