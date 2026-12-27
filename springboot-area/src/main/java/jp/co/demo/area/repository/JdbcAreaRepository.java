package jp.co.demo.area.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import jp.co.demo.area.entity.Area;

/**
 * 面積データと調査日をMySQLから取得・更新するJDBCリポジトリ。
 */
@Repository
public class JdbcAreaRepository implements AreaRepository {

  private static final String AREA_ROWS_SQL = """
      SELECT lg.local_government_code,
             lg.prefecture_code,
             lg.unit_type,
             lg.unit_name,
             a.area_km2,
             a.area_note,
             a.survey_date,
             CAST(NULL AS SIGNED) AS report_row
      FROM tbl_area a
      JOIN tbl_local_government lg
        ON lg.local_government_code = a.local_government_code
      UNION ALL
      SELECT h.local_government_code,
             h.prefecture_code,
             h.unit_type,
             h.unit_name,
             h.area_km2,
             h.area_note,
             h.survey_date,
             h.report_row
      FROM tbl_area_snapshot h
      WHERE NOT EXISTS (
          SELECT 1
          FROM tbl_area current_area
          JOIN tbl_local_government current_lg
            ON current_lg.local_government_code = current_area.local_government_code
          WHERE current_area.survey_date = h.survey_date
            AND current_area.local_government_code = h.local_government_code
            AND current_lg.unit_name = h.unit_name
      )
      """;

  private static final String AREA_SELECT_SQL = """
      SELECT area_rows.local_government_code,
             area_rows.prefecture_code,
             p.prefecture_name,
             area_rows.unit_type,
             area_rows.unit_name,
             area_rows.area_km2,
             area_rows.area_note,
             area_rows.survey_date,
             s.source_name,
             s.source_url,
             area_rows.report_row
      FROM (
      """ + AREA_ROWS_SQL + """
      ) area_rows
      JOIN tbl_area_survey s
        ON s.survey_date = area_rows.survey_date
      JOIN tbl_prefecture p
        ON p.prefecture_code = area_rows.prefecture_code
      """;

  private final JdbcTemplate jdbcTemplate;

  public JdbcAreaRepository(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  @Override
  public List<Area> findLatestSurvey() {
    String sql = AREA_SELECT_SQL + """
        WHERE area_rows.survey_date = (SELECT MAX(survey_date) FROM tbl_area_survey)
        ORDER BY area_rows.prefecture_code,
                 CASE area_rows.unit_type WHEN 'PREFECTURE' THEN 0 ELSE 1 END,
                 area_rows.local_government_code,
                 area_rows.report_row
        """;
    return jdbcTemplate.query(sql, this::mapArea);
  }

  @Override
  public List<LocalDate> findSurveyDates() {
    return jdbcTemplate.queryForList(
        "SELECT DISTINCT survey_date FROM tbl_area_survey ORDER BY survey_date DESC",
        LocalDate.class);
  }

  @Override
  public List<String> findPrefectureNames() {
    return jdbcTemplate.queryForList(
        "SELECT prefecture_name FROM tbl_prefecture ORDER BY prefecture_code",
        String.class);
  }

  @Override
  public List<Area> findAreas(LocalDate surveyDate, String prefectureName, String keyword) {
    String sql = AREA_SELECT_SQL + """
        WHERE (? IS NULL OR area_rows.survey_date = ?)
          AND (? IS NULL OR p.prefecture_name = ?)
          AND (? IS NULL OR area_rows.unit_name LIKE ?
               OR area_rows.local_government_code LIKE ?)
        ORDER BY area_rows.prefecture_code,
                 CASE area_rows.unit_type WHEN 'PREFECTURE' THEN 0 ELSE 1 END,
                 area_rows.local_government_code,
                 area_rows.report_row
        """;

    String likeKeyword = keyword == null || keyword.isBlank()
        ? null
        : "%" + keyword.trim() + "%";
    String prefecture = prefectureName == null || prefectureName.isBlank()
        ? null
        : prefectureName;

    return jdbcTemplate.query(
        sql,
        this::mapArea,
        surveyDate, surveyDate,
        prefecture, prefecture,
        likeKeyword, likeKeyword, likeKeyword);
  }

  @Override
  public Optional<Area> findArea(
      String localGovernmentCode, LocalDate surveyDate, Integer reportRow) {
    String sql = AREA_SELECT_SQL + """
        WHERE area_rows.local_government_code = ?
          AND area_rows.survey_date = ?
        """ + (reportRow == null ? "" : " AND area_rows.report_row = ?")
        + " LIMIT 1";
    if (reportRow == null) {
      return jdbcTemplate.query(sql, this::mapArea, localGovernmentCode, surveyDate)
          .stream()
          .findFirst();
    }
    return jdbcTemplate.query(sql, this::mapArea, localGovernmentCode, surveyDate, reportRow)
        .stream()
        .findFirst();
  }

  private Area mapArea(ResultSet resultSet, int rowNumber) throws SQLException {
    int reportRow = resultSet.getInt("report_row");
    Integer reportRowValue = resultSet.wasNull() ? null : reportRow;
    return new Area(
        resultSet.getString("local_government_code"),
        resultSet.getInt("prefecture_code"),
        resultSet.getString("prefecture_name"),
        resultSet.getString("unit_type"),
        resultSet.getString("unit_name"),
        resultSet.getBigDecimal("area_km2"),
        resultSet.getString("area_note"),
        resultSet.getDate("survey_date").toLocalDate(),
        resultSet.getString("source_name"),
        resultSet.getString("source_url"),
        reportRowValue);
  }
}
