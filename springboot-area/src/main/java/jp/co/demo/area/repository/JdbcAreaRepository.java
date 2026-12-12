package jp.co.demo.area.repository;

import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import jp.co.demo.area.entity.Area;

@Repository
public class JdbcAreaRepository implements AreaRepository {

  private final JdbcTemplate jdbcTemplate;

  public JdbcAreaRepository(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  @Override
  public List<Area> findLatestSurvey() {
    String sql = """
        SELECT lg.local_government_code,
               lg.prefecture_code,
               p.prefecture_name,
               lg.unit_type,
               lg.unit_name,
               a.area_km2,
               a.area_note,
               a.survey_date,
               s.source_name,
               s.source_url
        FROM tbl_area a
        JOIN tbl_local_government lg
          ON lg.local_government_code = a.local_government_code
        JOIN tbl_area_survey s
          ON s.survey_date = a.survey_date
        JOIN tbl_prefecture p
          ON p.prefecture_code = lg.prefecture_code
        WHERE a.survey_date = (SELECT MAX(survey_date) FROM tbl_area)
        ORDER BY lg.prefecture_code,
                 CASE lg.unit_type WHEN 'PREFECTURE' THEN 0 ELSE 1 END,
                 lg.local_government_code
        """;

    return jdbcTemplate.query(sql, (resultSet, rowNumber) -> new Area(
        resultSet.getString("local_government_code"),
        resultSet.getInt("prefecture_code"),
        resultSet.getString("prefecture_name"),
        resultSet.getString("unit_type"),
        resultSet.getString("unit_name"),
        resultSet.getBigDecimal("area_km2"),
        resultSet.getString("area_note"),
        resultSet.getDate("survey_date").toLocalDate(),
        resultSet.getString("source_name"),
        resultSet.getString("source_url")));
  }
}
