package jp.co.demo.gsi.parser;

import java.io.IOException;
import java.io.StringReader;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import jp.co.demo.gsi.model.AreaRecord;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Component;

/**
 * 国土地理院の面積調CSVから指定日の都道府県・市区町村データを抽出する。
 */
@Component
public class GsiAreaCsvParser {

    private static final int HEADER_RECORD_INDEX = 4;
    private static final Pattern NUMERIC_CODE = Pattern.compile("\\d{4,5}");

    /**
     * CSVから都道府県行と市区町村行を抽出し、出典情報を付けたレコードに変換する。
     *
     * @param csv        国土地理院が公開するCSV本文
     * @param surveyDate 抽出対象日
     * @param sourceName SQLに記録する出典名
     * @param sourceUrl  SQLに記録する出典PDFのURL
     * @param userName   登録・更新ユーザー名
     * @return 抽出した面積レコード
     * @throws IOException              CSVの解析に失敗した場合
     * @throws IllegalArgumentException 必要な列または対象データが見つからない場合
     */
    public List<AreaRecord> parse(
            String csv,
            LocalDate surveyDate,
            String sourceName,
            String sourceUrl,
            String userName) throws IOException {
        List<CSVRecord> records = parseRecords(csv);
        if (records.size() <= HEADER_RECORD_INDEX) {
            throw new IllegalArgumentException("CSVにヘッダー行がありません");
        }

        CSVRecord header = records.get(HEADER_RECORD_INDEX);
        Map<String, Integer> prefectureCodes = findPrefectureCodes(records, header);
        if (prefectureCodes.isEmpty()) {
            throw new IllegalArgumentException("都道府県の面積行が見つかりません");
        }

        ColumnIndexes columns = findColumnIndexes(header, surveyDate);
        List<AreaRecord> result = new ArrayList<>();

        for (int i = HEADER_RECORD_INDEX + 1; i < records.size(); i++) {
            CSVRecord row = records.get(i);
            String code = value(row, columns.code());
            String prefectureName = value(row, columns.prefecture());
            String municipalityName = value(row, columns.municipality());

            if (!NUMERIC_CODE.matcher(code).matches() || prefectureName.isBlank()) {
                continue;
            }

            Integer prefectureCode = prefectureCodes.get(prefectureName);
            if (prefectureCode == null) {
                continue;
            }

            boolean prefectureRow = municipalityName.isBlank()
                    && value(row, columns.group()).isBlank();
            if (!prefectureRow && municipalityName.isBlank()) {
                continue;
            }

            BigDecimal area = parseArea(value(row, columns.area()), code);
            String name = prefectureRow ? prefectureName : municipalityName;
            String type = prefectureRow ? "PREFECTURE" : "MUNICIPALITY";
            String note = value(row, columns.note());

            result.add(new AreaRecord(
                    code,
                    prefectureCode,
                    type,
                    name,
                    area,
                    note.isBlank() ? null : note,
                    surveyDate,
                    sourceName,
                    sourceUrl,
                    userName,
                    userName));
        }

        if (result.isEmpty()) {
            throw new IllegalArgumentException("指定日の面積データ行が見つかりません");
        }
        return List.copyOf(result);
    }

    /**
     * CSVのヘッダーに指定日の面積列と備考列が存在するか判定する。
     *
     * @param csv        国土地理院が公開するCSV本文
     * @param surveyDate 確認対象日
     * @return 両方の列が存在する場合は {@code true}
     * @throws IOException CSVの解析に失敗した場合
     */
    public boolean containsSurveyDate(String csv, LocalDate surveyDate) throws IOException {
        List<CSVRecord> records = parseRecords(csv);
        if (records.size() <= HEADER_RECORD_INDEX) {
            return false;
        }
        CSVRecord header = records.get(HEADER_RECORD_INDEX);
        String dateHeader = japaneseDateHeader(surveyDate);
        /**
         * 指定処理を実行する。
         */
        return hasColumn(header, dateHeader + "(k㎡)")
                && hasColumn(header, dateHeader + "備考");
    }

    /**
     * 入力データを解析する。
     */
    private List<CSVRecord> parseRecords(String csv) throws IOException {
        /**
         * リソースを確保し、処理後に解放する。
         */
        try (CSVParser parser = CSVFormat.DEFAULT.parse(new StringReader(csv))) {
            return parser.getRecords();
        }
    }

    /**
     * 検索条件に一致する内容を取得する。
     */
    private Map<String, Integer> findPrefectureCodes(List<CSVRecord> records, CSVRecord header) {
        int codeIndex = indexOf(header, "標準地域コード");
        int prefectureIndex = indexOf(header, "都道府県");
        int groupIndex = findGroupIndex(header);
        int municipalityIndex = indexOf(header, "市区町村");
        Map<String, Integer> result = new LinkedHashMap<>();

        for (int i = HEADER_RECORD_INDEX + 1; i < records.size(); i++) {
            CSVRecord row = records.get(i);
            String code = value(row, codeIndex);
            String prefecture = value(row, prefectureIndex);
            if (NUMERIC_CODE.matcher(code).matches()
                    && !prefecture.isBlank()
                    && value(row, groupIndex).isBlank()
                    && value(row, municipalityIndex).isBlank()) {
                int prefectureCode = Integer.parseInt(code) / 1000;
                if (prefectureCode < 1 || prefectureCode > 47) {
                    throw new IllegalArgumentException(
                            "都道府県コードを判定できません: " + code + " (" + prefecture + ")");
                }
                Integer previousCode = result.putIfAbsent(prefecture, prefectureCode);
                if (previousCode != null && previousCode != prefectureCode) {
                    throw new IllegalArgumentException(
                            "都道府県名に複数の都道府県コードがあります: " + prefecture);
                }
            }
        }
        return result;
    }

    /**
     * 検索条件に一致する内容を取得する。
     */
    private ColumnIndexes findColumnIndexes(CSVRecord header, LocalDate surveyDate) {
        String dateHeader = japaneseDateHeader(surveyDate);
        int areaIndex = indexOf(header, dateHeader + "(k㎡)");
        int noteIndex = indexOf(header, dateHeader + "備考");
        int codeIndex = indexOf(header, "標準地域コード");
        int prefectureIndex = indexOf(header, "都道府県");
        int municipalityIndex = indexOf(header, "市区町村");
        int groupIndex = findGroupIndex(header);
        return new ColumnIndexes(
                codeIndex, prefectureIndex, groupIndex, municipalityIndex, areaIndex, noteIndex);
    }

    /**
     * 検索条件に一致する内容を取得する。
     */
    private int findGroupIndex(CSVRecord header) {
        for (int i = 0; i < header.size(); i++) {
            if (header.get(i).startsWith("郡")) {
                return i;
            }
        }
        throw new IllegalArgumentException("郡・支庁等の列が見つかりません");
    }

    /**
     * 指定処理を実行する。
     */
    private int indexOf(CSVRecord header, String columnName) {
        for (int i = 0; i < header.size(); i++) {
            String value = header.get(i);
            if (i == 0) {
                value = value.replace("\uFEFF", "");
            }
            if (columnName.equals(value)) {
                return i;
            }
        }
        throw new IllegalArgumentException("CSVに必要な列がありません: " + columnName);
    }

    /**
     * 指定処理を実行する。
     */
    private boolean hasColumn(CSVRecord header, String columnName) {
        for (int i = 0; i < header.size(); i++) {
            String value = header.get(i);
            if (i == 0) {
                value = value.replace("\uFEFF", "");
            }
            if (columnName.equals(value)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 指定処理を実行する。
     */
    private String value(CSVRecord record, int index) {
        if (index < 0 || index >= record.size()) {
            return "";
        }
        return record.get(index).trim();
    }

    /**
     * 入力データを解析する。
     */
    private BigDecimal parseArea(String value, String code) {
        if (value.isBlank()) {
            throw new IllegalArgumentException("面積が空です。標準地域コード: " + code);
        }
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(
                    "面積を数値に変換できません。標準地域コード: " + code + ", 値: " + value,
                    exception);
        }
    }

    /**
     * 指定処理を実行する。
     */
    private String japaneseDateHeader(LocalDate date) {
        if (date.isBefore(LocalDate.of(2019, 5, 1))) {
            throw new IllegalArgumentException("令和元年5月1日以降の日付を指定してください");
        }
        int reiwaYear = date.getYear() - 2018;
        return "令和" + reiwaYear + "年" + date.getMonthValue() + "月" + date.getDayOfMonth() + "日";
    }

    /**
     * 指定処理を実行する。
     */
    private record ColumnIndexes(
            int code,
            int prefecture,
            int group,
            int municipality,
            int area,
            int note) {
    }
}
