package jp.co.demo.gsi.area.writer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

import jp.co.demo.gsi.area.model.AreaRecord;
import org.springframework.stereotype.Component;

/**
 * 面積レコードをMySQLで実行できるINSERT SQLファイルに変換する。
 */
@Component
public class AreaSqlWriter {

    private static final int BATCH_SIZE = 250;
    private static final String INSERT_LOCAL_GOVERNMENTS = """
            INSERT INTO tbl_local_government
                (local_government_code, prefecture_code, unit_type, unit_name)
            VALUES
            """;
    private static final String INSERT_SURVEY = """
            INSERT INTO tbl_area_survey (survey_date, source_name, source_url)
            VALUES
            """;
    private static final String INSERT_AREAS = """
            INSERT INTO tbl_area
                (local_government_code, survey_date, area_km2, area_note, created_by, updated_by)
            VALUES
            """;

    /**
     * 面積レコードをトランザクション付きのSQLファイルとして書き出す。
     *
     * @param areas      SQLへ出力する面積レコード
     * @param outputPath 出力ファイルのパス。親ディレクトリがなければ作成する
     * @throws IOException              出力先の作成またはファイル書き込みに失敗した場合
     * @throws IllegalArgumentException データが空、または調査日・出典が混在する場合
     */
    public void write(List<AreaRecord> areas, Path outputPath) throws IOException {
        Path parent = outputPath.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.writeString(outputPath, generate(areas), StandardCharsets.UTF_8);
    }

    /**
     * 面積レコードから調査情報、自治体情報、面積情報の登録SQLを生成する。
     *
     * @param areas 同一調査日・出典の面積レコード
     * @return トランザクションと検証用SQLコメントを含むMySQLスクリプト
     * @throws IllegalArgumentException レコードが空、調査日・出典が混在、または自治体コードが重複する場合
     */
    public String generate(List<AreaRecord> areas) {
        if (areas.isEmpty()) {
            throw new IllegalArgumentException("INSERT対象のデータがありません");
        }
        Map<String, AreaRecord> localGovernments = validateAndCollectLocalGovernments(areas);
        StringBuilder sql = new StringBuilder();
        LocalDate surveyDate = areas.get(0).surveyDate();
        sql.append("-- Generated from the Geospatial Information Authority of Japan area CSV.\n");
        sql.append("-- Survey date: ").append(surveyDate).append("; records: ").append(areas.size()).append(".\n");
        sql.append("SET NAMES utf8mb4;\n");
        sql.append("USE prefdb;\n\n");
        sql.append("START TRANSACTION;\n");

        sql.append(INSERT_SURVEY)
                .append("    ").append(toSurveyValues(areas.get(0))).append(";\n\n");
        appendBatchedInserts(
                sql,
                INSERT_LOCAL_GOVERNMENTS,
                new ArrayList<>(localGovernments.values()),
                this::toLocalGovernmentValues);
        appendBatchedInserts(sql, INSERT_AREAS, areas, this::toAreaValues);

        sql.append("COMMIT;\n\n");
        sql.append("-- Verify: SELECT COUNT(*) FROM tbl_area WHERE survey_date = '")
                .append(surveyDate)
                .append("';\n");
        return sql.toString();
    }

    /**
     * 調査日と出典の整合性、自治体コードの一意性を検証し自治体情報を集める。
     *
     * @param areas SQLへ出力する面積レコード
     * @return 自治体コード順に登録された自治体情報
     * @throws IllegalArgumentException 調査日・出典が混在するか、自治体情報が重複する場合
     */
    private Map<String, AreaRecord> validateAndCollectLocalGovernments(List<AreaRecord> areas) {
        AreaRecord first = areas.get(0);
        Map<String, AreaRecord> localGovernments = new LinkedHashMap<>();

        for (AreaRecord area : areas) {
            if (!Objects.equals(first.surveyDate(), area.surveyDate())
                    || !Objects.equals(first.sourceName(), area.sourceName())
                    || !Objects.equals(first.sourceUrl(), area.sourceUrl())) {
                throw new IllegalArgumentException(
                        "一つのSQLファイルには同じ調査日・出典のデータだけを指定してください");
            }
            AreaRecord previous = localGovernments.putIfAbsent(area.localGovernmentCode(), area);
            if (previous != null) {
                if (previous.prefectureCode() != area.prefectureCode()
                        || !Objects.equals(previous.unitType(), area.unitType())
                        || !Objects.equals(previous.unitName(), area.unitName())) {
                    throw new IllegalArgumentException(
                            "自治体コードに複数の基本情報があります: " + area.localGovernmentCode());
                }
                throw new IllegalArgumentException(
                        "自治体コードが重複しています: " + area.localGovernmentCode());
            }
        }
        return localGovernments;
    }

    /**
     * レコードを最大 {@value #BATCH_SIZE} 件ずつに分けてINSERT文へ追加する。
     *
     * @param sql 生成中のSQL
     * @param insertColumns INSERT文のテーブル・列指定
     * @param records 出力するレコード
     * @param toValues レコードをSQL値句に変換する関数
     */
    private void appendBatchedInserts(
            StringBuilder sql,
            String insertColumns,
            List<AreaRecord> records,
            Function<AreaRecord, String> toValues) {
        for (int start = 0; start < records.size(); start += BATCH_SIZE) {
            int end = Math.min(start + BATCH_SIZE, records.size());
            sql.append(insertColumns);
            for (int i = start; i < end; i++) {
                sql.append("    ").append(toValues.apply(records.get(i)));
                sql.append(i + 1 < end ? ",\n" : ";\n\n");
            }
        }
    }

    /**
     * 調査日と出典情報を調査テーブル用のSQL値句に変換する。
     *
     * @param area 出典情報を持つ面積レコード
     * @return INSERT文へ追加する値句
     */
    private String toSurveyValues(AreaRecord area) {
        return "("
                + quote(area.surveyDate().toString()) + ", "
                + quote(area.sourceName()) + ", "
                + quote(area.sourceUrl())
                + ")";
    }

    /**
     * 自治体コード、都道府県コード、区分、名称をSQL値句に変換する。
     *
     * @param area 変換する面積レコード
     * @return 自治体テーブル用の値句
     */
    private String toLocalGovernmentValues(AreaRecord area) {
        return "("
                + quote(area.localGovernmentCode()) + ", "
                + area.prefectureCode() + ", "
                + quote(area.unitType()) + ", "
                + quote(area.unitName())
                + ")";
    }

    /**
     * 面積、備考、登録者情報を面積テーブル用のSQL値句に変換する。
     *
     * @param area 変換する面積レコード
     * @return 面積テーブル用の値句
     */
    private String toAreaValues(AreaRecord area) {
        return "("
                + quote(area.localGovernmentCode()) + ", "
                + quote(area.surveyDate().toString()) + ", "
                + area.areaKm2().toPlainString() + ", "
                + nullableQuote(area.areaNote()) + ", "
                + quote(area.createdBy()) + ", "
                + quote(area.updatedBy())
                + ")";
    }

    /**
     * 値が {@code null} ならSQLのNULL、それ以外なら引用符付き文字列にする。
     *
     * @param value SQLへ出力する文字列
     * @return SQLのNULLまたは引用符付き文字列
     */
    private String nullableQuote(String value) {
        return value == null ? "NULL" : quote(value);
    }

    /**
     * SQL文字列リテラル用に単一引用符を二重化して値を囲む。
     *
     * @param value SQLへ出力する文字列
     * @return SQL文字列リテラル
     */
    private String quote(String value) {
        return "'" + value.replace("'", "''") + "'";
    }
}

