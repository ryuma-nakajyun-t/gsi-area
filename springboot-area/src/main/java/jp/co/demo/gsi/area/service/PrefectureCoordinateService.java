package jp.co.demo.gsi.area.service;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jp.co.demo.gsi.area.model.PrefectureCoordinate;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

/**
 * 同梱CSVから都道府県の代表地点と座標を読み込む。
 */
@Service
public class PrefectureCoordinateService {

    private static final String CSV_RESOURCE = "data/pref.csv";
    private static final List<String> HEADERS = List.of(
            "自治体コード", "都道府県名", "市区名", "緯度(北緯)[60進数]", "経度(東経)[60進数]");
    private static final Pattern DMS_PATTERN = Pattern.compile("(\\d+)°(\\d+)′(\\d+)″");

    /**
     * クラスパス上のCSVを読み込み、都道府県の代表地点と十進座標を返す。
     *
     * @return CSVに記録された都道府県座標の不変一覧
     * @throws IOException CSVの読み込み、列構成、またはデータ値が不正な場合
     */
    public List<PrefectureCoordinate> findAll() throws IOException {
        try (Reader reader = new InputStreamReader(
                // UTF-8で同梱CSVを開き、CSVパーサーへ渡す。
                new ClassPathResource(CSV_RESOURCE).getInputStream(), StandardCharsets.UTF_8);
                CSVParser parser = CSVFormat.DEFAULT.parse(reader)) {
            List<CSVRecord> rows = parser.getRecords();
            if (rows.isEmpty()) {
                throw new IOException("都道府県CSVにヘッダーがありません: " + CSV_RESOURCE);
            }
            // BOMを除去してから固定の列名・列順を検証する。
            validateHeader(rows.get(0));

            List<PrefectureCoordinate> coordinates = new ArrayList<>();
            for (int i = 1; i < rows.size(); i++) {
                CSVRecord row = rows.get(i);
                if (row.size() != HEADERS.size()) {
                    throw new IOException("都道府県CSVの列数が不正です (row "
                            + row.getRecordNumber() + ")");
                }

                try {
                    int prefectureCode = Integer.parseInt(value(row, 0));
                    if (prefectureCode < 1 || prefectureCode > 47) {
                        throw new IllegalArgumentException("都道府県コードが範囲外です");
                    }
                    String latitudeDms = value(row, 3);
                    String longitudeDms = value(row, 4);
                    coordinates.add(new PrefectureCoordinate(
                            prefectureCode,
                            // CSVの都道府県名を保持する。
                            value(row, 1),
                            // CSVの代表地点市区名を保持する。
                            value(row, 2),
                            latitudeDms,
                            longitudeDms,
                            // 緯度を度分秒から十進数へ変換する。
                            parseDms(latitudeDms),
                            // 経度を度分秒から十進数へ変換する。
                            parseDms(longitudeDms)));
                } catch (IllegalArgumentException exception) {
                    throw new IOException("都道府県CSVの値が不正です (row "
                            + row.getRecordNumber() + ")", exception);
                }
            }
            if (coordinates.isEmpty()) {
                throw new IOException("都道府県CSVにデータ行がありません: " + CSV_RESOURCE);
            }
            return List.copyOf(coordinates);
        }
    }

    /**
     * 度分秒表記の座標を十進数へ変換する。
     *
     * @param dms 「度°分′秒″」形式の座標
     * @return 十進数の角度
     * @throws IllegalArgumentException 書式が不正、または分・秒が59を超える場合
     */
    static double parseDms(String dms) {
        Matcher matcher = DMS_PATTERN.matcher(dms);
        if (!matcher.matches()) {
            throw new IllegalArgumentException("度分秒形式が不正です: " + dms);
        }

        try {
            int degrees = Integer.parseInt(matcher.group(1));
            int minutes = Integer.parseInt(matcher.group(2));
            int seconds = Integer.parseInt(matcher.group(3));
            if (minutes > 59 || seconds > 59) {
                throw new IllegalArgumentException("分または秒が範囲外です: " + dms);
            }
            return degrees + minutes / 60.0 + seconds / 3600.0;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("度分秒の数値が範囲外です: " + dms, exception);
        }
    }

    /**
     * CSVの列数と列名が期待する構成であることを検証する。
     *
     * @param header CSVのヘッダー行
     * @throws IOException 列数または列名が期待値と異なる場合
     */
    private void validateHeader(CSVRecord header) throws IOException {
        if (header.size() != HEADERS.size()) {
            throw new IOException("都道府県CSVのヘッダーが不正です: " + CSV_RESOURCE);
        }
        for (int i = 0; i < HEADERS.size(); i++) {
            String actual = header.get(i);
            if (i == 0) {
                actual = actual.replace("\uFEFF", "");
            }
            if (!HEADERS.get(i).equals(actual.trim())) {
                throw new IOException("都道府県CSVのヘッダーが不正です: " + CSV_RESOURCE);
            }
        }
    }

    /**
     * CSV行の指定列を前後空白を除いて返す。
     *
     * @param row CSVデータ行
     * @param index 読み取る列インデックス
     * @return 前後空白を除去した列値
     */
    private String value(CSVRecord row, int index) {
        return row.get(index).trim();
    }
}

