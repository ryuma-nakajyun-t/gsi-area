package jp.co.demo.gsi.area.parser;

import java.io.IOException;
import java.io.StringReader;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import jp.co.demo.gsi.area.model.AreaRecord;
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
        return hasColumn(header, dateHeader + "(k㎡)")
                && hasColumn(header, dateHeader + "備考");
    }

    /**
     * CSV本文をCSVレコードへ分解する。
     *
     * @param csv 国土地理院が公開するCSV本文
     * @return CSVの各行
     * @throws IOException CSVの解析に失敗した場合
     */
    private List<CSVRecord> parseRecords(String csv) throws IOException {
        try (CSVParser parser = CSVFormat.DEFAULT.parse(new StringReader(csv))) {
            return parser.getRecords();
        }
    }

    /**
     * CSV中の都道府県行から都道府県名と都道府県コードの対応を作る。
     *
     * @param records CSV全行
     * @param header CSVの列名行
     * @return 都道府県名をキー、都道府県コードを値とする対応表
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
     * ヘッダーから標準地域コードや指定日の面積・備考列の位置を特定する。
     *
     * @param header CSVの列名行
     * @param surveyDate 面積列を特定する調査日
     * @return 各データ列のインデックス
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
     * 「郡」で始まる郡・支庁等の列の位置を探す。
     *
     * @param header CSVの列名行
     * @return 郡・支庁等の列インデックス
     * @throws IllegalArgumentException 該当する列がない場合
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
     * BOMを除去して列名と一致するヘッダー列の位置を返す。
     *
     * @param header CSVの列名行
     * @param columnName 探す列名
     * @return 一致する列のインデックス
     * @throws IllegalArgumentException 必要な列がない場合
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
     * BOMを考慮してヘッダーに指定列が含まれるか調べる。
     *
     * @param header CSVの列名行
     * @param columnName 確認する列名
     * @return 列が存在する場合は {@code true}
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
     * 行の指定列を前後空白を除いて返し、列が範囲外なら空文字を返す。
     *
     * @param record CSVデータ行
     * @param index 読み取る列インデックス
     * @return 列値。範囲外の場合は空文字
     */
    private String value(CSVRecord record, int index) {
        if (index < 0 || index >= record.size()) {
            return "";
        }
        return record.get(index).trim();
    }

    /**
     * 面積文字列を十進数に変換する。
     *
     * @param value CSVに記録された面積
     * @param code エラー表示に使う標準地域コード
     * @return 変換した平方キロメートル値
     * @throws IllegalArgumentException 面積が空、または数値として不正な場合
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
     * 2019年5月1日以降の日付をCSVヘッダー用の令和年月日に変換する。
     *
     * @param date ヘッダー化する日付
     * @return 「令和N年M月D日」形式の文字列
     * @throws IllegalArgumentException 2019年5月1日より前の日付の場合
     */
    private String japaneseDateHeader(LocalDate date) {
        if (date.isBefore(LocalDate.of(2019, 5, 1))) {
            throw new IllegalArgumentException("令和元年5月1日以降の日付を指定してください");
        }
        int reiwaYear = date.getYear() - 2018;
        return "令和" + reiwaYear + "年" + date.getMonthValue() + "月" + date.getDayOfMonth() + "日";
    }

    /**
     * CSVの各列のインデックスを保持する。
     *
     * @param code 標準地域コード列
     * @param prefecture 都道府県列
     * @param group 郡・支庁等の列
     * @param municipality 市区町村列
     * @param area 面積列
     * @param note 備考列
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

