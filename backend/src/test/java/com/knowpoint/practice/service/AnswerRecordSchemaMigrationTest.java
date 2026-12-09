package com.knowpoint.practice.service;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AnswerRecordSchemaMigrationTest {

    @Test
    void removesLegacyDuplicatesBeforeCreatingUniqueIndex() throws Exception {
        String url = "jdbc:h2:mem:answer-record-migration;MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER,VALUE,KEY";
        try (Connection connection = DriverManager.getConnection(url, "sa", "");
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE answer_record ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY, user_id BIGINT NOT NULL, question_id BIGINT NOT NULL,"
                    + "session_id VARCHAR(64), selected_answer VARCHAR(10), standard_answer VARCHAR(10),"
                    + "is_correct TINYINT, duration_seconds INT, practice_mode VARCHAR(30), answered_at DATETIME)");
            statement.execute("INSERT INTO answer_record (user_id, question_id, session_id, selected_answer,"
                    + " standard_answer, is_correct) VALUES (2, 1, 'session-1', 'A', 'A', 1)");
            statement.execute("INSERT INTO answer_record (user_id, question_id, session_id, selected_answer,"
                    + " standard_answer, is_correct) VALUES (2, 1, 'session-1', 'B', 'A', 0)");

            ScriptUtils.executeSqlScript(connection, new ClassPathResource("db/schema.sql"));

            try (ResultSet result = statement.executeQuery(
                    "SELECT COUNT(*) AS total, MIN(id) AS first_id FROM answer_record WHERE session_id = 'session-1'")) {
                result.next();
                assertEquals(1, result.getLong("total"));
                assertEquals(1L, result.getLong("first_id"));
            }
            assertThrows(SQLException.class, () -> statement.execute(
                    "INSERT INTO answer_record (user_id, question_id, session_id, selected_answer,"
                            + " standard_answer, is_correct) VALUES (2, 1, 'session-1', 'B', 'A', 0)"));
        }
    }
}
