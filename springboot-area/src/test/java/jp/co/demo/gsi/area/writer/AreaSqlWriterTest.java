package jp.co.demo.gsi.area.writer;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import jp.co.demo.gsi.area.model.AreaRecord;
import jp.co.demo.gsi.area.writer.AreaSqlWriter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AreaSqlWriterTest {

    @TempDir
    Path tempDir;

    /**
     * 出力内容を書き込む。
     */
    @Test
    void writesUtf8SqlAndEscapesSingleQuotes() throws Exception {
        // 事前準備
        AreaRecord record = new AreaRecord(
                "01101",
                1,
                "MUNICIPALITY",
                "Test's district",
                /**
                 * 指定処理を実行する。
                 */
                new BigDecimal("12.34"),
                "Owner's note",
                LocalDate.of(2026, 7, 1),
                "Official source",
                "https://example.test/area.pdf",
                "user's name",
                "user's name");
        Path output = tempDir.resolve("area.sql");

        /**
         * 指定処理を実行する。
         */
        new AreaSqlWriter().write(List.of(record), output);

        String sql = Files.readString(output);
        // 検証
        assertTrue(sql.contains("'Test''s district'"));
        // 検証
        assertTrue(sql.contains("'Owner''s note'"));
        // 検証
        assertTrue(sql.contains("'user''s name'"));
        // 検証
        assertTrue(sql.contains("INSERT INTO tbl_area_survey (survey_date, source_name, source_url)"));
        // 検証
        assertTrue(sql.contains("INSERT INTO tbl_local_government"));
        // 検証
        assertTrue(sql.contains("(local_government_code, prefecture_code, unit_type, unit_name)"));
        
        // 検証
        assertTrue(sql.contains(
                "(local_government_code, survey_date, area_km2, area_note, created_by, updated_by)"));
        
        // 検証
        assertTrue(sql.contains("'01101', 1, 'MUNICIPALITY', 'Test''s district'"));
        
        // 検証
        assertTrue(sql.contains("COMMIT;"));
    }

    /**
     * 指定処理を実行する。
     */
    @Test
    void rejectsMixedSurveyDates() {
        // 事前準備
        // 実行
        AreaRecord first = record("01101", LocalDate.of(2026, 7, 1));
        AreaRecord second = record("01102", LocalDate.of(2025, 7, 1));

        
        // 検証
        assertThrows(IllegalArgumentException.class,
                () -> new AreaSqlWriter().write(List.of(first, second), tempDir.resolve("mixed.sql")));
    }

    /**
     * 指定処理を実行する。
     */
    @Test
    void rejectsDuplicateLocalGovernmentCodes() {
        // 事前準備
        // 実行
        AreaRecord first = record("01101", LocalDate.of(2026, 7, 1));
        AreaRecord duplicate = record("01101", LocalDate.of(2026, 7, 1));

        
        // 検証
        assertThrows(IllegalArgumentException.class,
                () -> new AreaSqlWriter().write(List.of(first, duplicate), tempDir.resolve("duplicate.sql")));
    }

    /**
     * 指定処理を実行する。
     */
    @Test
    void rejectsEmptyData() {
        // 事前準備
        
        // 検証
        assertThrows(IllegalArgumentException.class,
                // 実行
                () -> new AreaSqlWriter().write(List.of(), tempDir.resolve("empty.sql")));
    }

    
    /**
     * 指定されたデータを記録する。
     */
    private AreaRecord record(String code, LocalDate surveyDate) {
        return new AreaRecord(
                code,
                1,
                "MUNICIPALITY",
                "Test district",
                /**
                 * 指定処理を実行する。
                 */
                new BigDecimal("12.34"),
                null,
                surveyDate,
                "Official source",
                "https://example.test/area.pdf",
                "master",
                "master");
    }
}

