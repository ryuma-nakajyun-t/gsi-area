package jp.co.demo.gsi.n03.repository;

import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import jp.co.demo.gsi.n03.entity.N03FeatureCollection;
import jp.co.demo.gsi.n03.entity.N03Prefecture;

/**
 * 行政区域テーブルへ空間検索を行うJDBCリポジトリ。
 */
@Repository
public class JdbcN03BoundaryRepository implements N03BoundaryRepository {

    private static final String TABLE = "tbl_n03_admin_boundary_20260101";
    private static final double SIMPLIFICATION_TOLERANCE = 0.00005;

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    /**
     * 行政区域テーブルへの検索とGeoJSON解析に使う依存を設定する。
     *
     * @param jdbcTemplate SQL検索に使うJDBCテンプレート
     * @param objectMapper GeoJSONジオメトリの解析に使うJSONマッパー
     */
    public JdbcN03BoundaryRepository(
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    /**
     * 境界テーブルから都道府県コードと代表名をコード順に取得する。
     *
     * @return 都道府県コードと名称の一覧
     */
    public List<N03Prefecture> findPrefectures() {
        String sql = """
                SELECT LEFT(n03_007, 2) AS prefecture_code,
                       MAX(n03_001) AS prefecture_name
                FROM %s
                GROUP BY LEFT(n03_007, 2)
                ORDER BY LEFT(n03_007, 2)
                """.formatted(TABLE);

        return jdbcTemplate.query(sql, (resultSet, rowNumber) -> new N03Prefecture(
                resultSet.getString("prefecture_code"),
                resultSet.getString("prefecture_name")));
    }

    @Override
    /**
     * 指定都道府県の行政区域ジオメトリと属性を取得してGeoJSONにまとめる。
     *
     * @param prefectureCode 2桁の都道府県コード
     * @return 指定都道府県のGeoJSON FeatureCollection
     */
    public N03FeatureCollection findByPrefectureCode(String prefectureCode) {
        String sql = """
                SELECT ST_AsGeoJSON(ST_Simplify(geom, ?)) AS geometry_json,
                       COALESCE(
                           NULLIF(n03_005, ''),
                           NULLIF(n03_004, ''),
                           NULLIF(n03_003, ''),
                           n03_001
                       ) AS area_name,
                       n03_007 AS administrative_area_code
                FROM %s
                WHERE n03_007 LIKE ?
                ORDER BY n03_007
                """.formatted(TABLE);

        List<N03FeatureCollection.Feature> features = jdbcTemplate.query(
                sql,
                (resultSet, rowNumber) -> new N03FeatureCollection.Feature(
                        "Feature",
                        readGeometry(resultSet.getString("geometry_json")),
                        new N03FeatureCollection.Properties(
                                resultSet.getString("area_name"),
                                resultSet.getString("administrative_area_code"))),
                SIMPLIFICATION_TOLERANCE,
                prefectureCode + "%");

        return new N03FeatureCollection("FeatureCollection", features);
    }

    /**
     * GeoJSON文字列をJacksonのJSONツリーに変換する。
     *
     * @param geometryJson データベースから取得したGeoJSONジオメトリ
     * @return 解析したジオメトリJSON
     * @throws IllegalStateException ジオメトリが有効なJSONでない場合
     */
    private JsonNode readGeometry(String geometryJson) {
        try {
            return objectMapper.readTree(geometryJson);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("N03 geometry is not valid GeoJSON", exception);
        }
    }
}

