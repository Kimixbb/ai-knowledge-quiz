-- MySQL 8：为已有 answer_record 表启用会话题目首次作答幂等。
-- 执行前请备份数据库。重复记录保留每组 (session_id, question_id) 的 MIN(id)。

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

SET @index_exists = (
    SELECT COUNT(*)
    FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'answer_record'
      AND index_name = 'uk_answer_session_question'
);

SET @create_index_sql = IF(
    @index_exists = 0,
    'ALTER TABLE answer_record ADD UNIQUE KEY uk_answer_session_question (session_id, question_id)',
    'SELECT 1'
);

PREPARE statement FROM @create_index_sql;
EXECUTE statement;
DEALLOCATE PREPARE statement;
