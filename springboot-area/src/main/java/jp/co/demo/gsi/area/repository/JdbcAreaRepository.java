package jp.co.demo.gsi.area.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Repository;

import jp.co.demo.gsi.area.entity.Area;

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

  private static final String CURRENT_AREA_ROWS_SQL = """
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
      """;

  private static final String CURRENT_AREA_SELECT_SQL = """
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
      """ + CURRENT_AREA_ROWS_SQL + """
      ) area_rows
      JOIN tbl_area_survey s
        ON s.survey_date = area_rows.survey_date
      JOIN tbl_prefecture p
        ON p.prefecture_code = area_rows.prefecture_code
      """;

  private final JdbcTemplate jdbcTemplate;

  /**
   * 面積データを検索するJDBCテンプレートを設定する。
   *
   * @param jdbcTemplate SQL実行に使うJDBCテンプレート
   */
  public JdbcAreaRepository(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  @Override
  /**
   * 現行テーブルとスナップショットから最新調査日の全面積を取得する。
   *
   * <p>スナップショット検索に失敗した場合は、現行テーブルのみを検索する。</p>
   *
   * @return 最新調査日の面積一覧。データがない場合は空一覧
   */
  public List<Area> findLatestSurvey() {
    String sql = AREA_SELECT_SQL + """
        WHERE area_rows.survey_date = (SELECT MAX(survey_date) FROM tbl_area_survey)
        ORDER BY area_rows.prefecture_code,
                 CASE area_rows.unit_type WHEN 'PREFECTURE' THEN 0 ELSE 1 END,
                 area_rows.local_government_code,
                 area_rows.report_row
        """;
    try {
      return jdbcTemplate.query(sql, this::mapArea);
    } catch (DataAccessException exception) {
      String currentSql = CURRENT_AREA_SELECT_SQL + """
          WHERE area_rows.survey_date = (SELECT MAX(survey_date) FROM tbl_area_survey)
          ORDER BY area_rows.prefecture_code,
                   CASE area_rows.unit_type WHEN 'PREFECTURE' THEN 0 ELSE 1 END,
                   area_rows.local_government_code,
                   area_rows.report_row
          """;
      return jdbcTemplate.query(currentSql, this::mapArea);
    }
  }

  @Override
  /**
   * 調査テーブルに登録されている調査日を降順で取得する。
   *
   * @return 新しい順の調査日一覧
   */
  public List<LocalDate> findSurveyDates() {
    return jdbcTemplate.queryForList(
        """
        SELECT DISTINCT
               survey_date
        FROM tbl_area_survey
        ORDER BY survey_date DESC
        """,
        LocalDate.class);
  }

  @Override
  /**
   * 面積データに関連付けられた都道府県名をコード順に取得する。
   *
   * @return 都道府県名一覧
   */
  public List<String> findPrefectureNames() {
    return jdbcTemplate.queryForList(
        """
        SELECT
               prefecture_name
        FROM tbl_prefecture
        ORDER BY prefecture_code
        """,
        String.class);
  }

  @Override
  /**
   * 指定された調査日・都道府県・キーワードで現行面積と履歴面積を検索する。
   *
   * @param surveyDate 調査日。{@code null} の場合は指定なし
   * @param prefectureName 都道府県名。{@code null} または空欄の場合は指定なし
   * @param keyword 自治体名またはコードの部分一致条件。空欄の場合は指定なし
   * @return 条件に一致する面積一覧
   */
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

    try {
      return jdbcTemplate.query(
          sql,
          this::mapArea,
          surveyDate, surveyDate,
          prefecture, prefecture,
          likeKeyword, likeKeyword, likeKeyword);
    } catch (DataAccessException exception) {
      String currentSql = CURRENT_AREA_SELECT_SQL + """
          WHERE (? IS NULL OR area_rows.survey_date = ?)
            AND (? IS NULL OR p.prefecture_name = ?)
            AND (? IS NULL OR area_rows.unit_name LIKE ?
                 OR area_rows.local_government_code LIKE ?)
          ORDER BY area_rows.prefecture_code,
                   CASE area_rows.unit_type WHEN 'PREFECTURE' THEN 0 ELSE 1 END,
                   area_rows.local_government_code,
                   area_rows.report_row
          """;
      return jdbcTemplate.query(
          currentSql,
          this::mapArea,
          surveyDate, surveyDate,
          prefecture, prefecture,
          likeKeyword, likeKeyword, likeKeyword);
    }
  }

  @Override
  /**
   * 自治体コードと調査日で面積を検索し、指定時は報告書行番号も照合する。
   *
   * <p>履歴テーブルを検索できない場合は現行テーブルを検索し、行番号条件は適用しない。</p>
   *
   * @param localGovernmentCode 標準地域コード
   * @param surveyDate 面積調査日
   * @param reportRow PDF報告書の行番号。{@code null} の場合は行番号で絞り込まない
   * @return 一致する面積。見つからない場合は空
   */
  public Optional<Area> findArea(
      String localGovernmentCode, LocalDate surveyDate, Integer reportRow) {
    String sql = AREA_SELECT_SQL + """
        WHERE area_rows.local_government_code = ?
          AND area_rows.survey_date = ?
        """ + (reportRow == null ? "" : " AND area_rows.report_row = ?")
        + " LIMIT 1";
    try {
      if (reportRow == null) {
        return jdbcTemplate.query(sql, this::mapArea, localGovernmentCode, surveyDate)
            .stream()
            .findFirst();
      }
      return jdbcTemplate.query(sql, this::mapArea, localGovernmentCode, surveyDate, reportRow)
          .stream()
          .findFirst();
    } catch (DataAccessException exception) {
      String currentSql = CURRENT_AREA_SELECT_SQL + """
          WHERE area_rows.local_government_code = ?
            AND area_rows.survey_date = ?
          LIMIT 1
          """;
      return jdbcTemplate.query(currentSql, this::mapArea, localGovernmentCode, surveyDate)
          .stream()
          .findFirst();
    }
  }

  /**
   * SQL結果行を面積エンティティに変換する。
   *
   * @param resultSet 面積検索の結果行
   * @param rowNumber JDBCが渡す結果行番号（この処理では使用しない）
   * @return 結果行の値を保持した面積
   * @throws SQLException 結果列を読み込めない場合
   */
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

