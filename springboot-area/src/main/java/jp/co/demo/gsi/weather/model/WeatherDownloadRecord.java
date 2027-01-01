package jp.co.demo.gsi.weather.model;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

/**
 * MySQLに保存した気象データファイルのメタデータ。
 *
 * @param stationCode   気象庁の観測所コード
 * @param stationName   観測所名
 * @param regionCode    気象庁の地域コード
 * @param startDate     取得期間の開始日
 * @param endDate       取得期間の終了日
 * @param elementCodes  取得した気象項目コード（カンマ区切り）
 * @param fileName      保存ファイル名
 * @param contentType   保存ファイルのMIMEタイプ
 * @param downloadedAt  DBへの登録日時
 * @param fileSizeBytes 保存ファイルのサイズ（バイト）
 */
public record WeatherDownloadRecord(
        String stationCode,
        String stationName,
        String regionCode,
        LocalDate startDate,
        LocalDate endDate,
        String elementCodes,
        String fileName,
        String contentType,
        LocalDateTime downloadedAt,
        long fileSizeBytes) {

    /**
     * 保存された気象項目コードを画面表示用の名称に変換する。
     *
     * @return 気象項目名の一覧
     * @throws IllegalArgumentException 未対応の気象項目コードが含まれる場合
     */
    public List<String> getElementLabels() {
        return Arrays.stream(elementCodes.split(","))
                .map(WeatherElement::fromCode)
                .map(WeatherElement::getLabel)
                .toList();
    }

    /**
     * MIMEタイプから画面表示用のファイル形式を返す。
     *
     * @return ZIPファイルの場合は {@code ZIP}、それ以外は {@code CSV}
     */
    public String getFormatLabel() {
        return "application/zip".equals(contentType) ? "ZIP" : "CSV";
    }
}

