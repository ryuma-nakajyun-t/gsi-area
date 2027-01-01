package jp.co.demo.gsi.weather.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.springframework.stereotype.Service;

import jp.co.demo.gsi.weather.model.WeatherDownloadForm;
import jp.co.demo.gsi.weather.model.WeatherElement;

/**
 * 気象庁の観測データを期間分割して取得し、CSVまたはZIPへまとめるサービス。
 */
@Service
public class WeatherDataDownloadService {

    private static final int MAX_CHUNK_YEARS = 40;
    private static final long REQUEST_PAUSE_MILLIS = 1000;
    private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.BASIC_ISO_DATE;

    private final JmaObsdlClient jmaObsdlClient;

    /**
     * 気象データ取得処理に使用する気象庁OBS/DLクライアントを設定する。
     *
     * @param jmaObsdlClient 気象庁の観測データを取得するクライアント
     */
    public WeatherDataDownloadService(JmaObsdlClient jmaObsdlClient) {
        this.jmaObsdlClient = jmaObsdlClient;
    }

    /**
     * 東京観測所を対象に、指定期間・気象項目の気象データをダウンロードする。
     *
     * @param form 開始日、終了日、気象項目を含むダウンロード条件
     * @return 取得したCSVまたはZIPとファイル名を含むダウンロード結果
     * @throws IOException 気象庁OBS/DLとの通信または出力データの生成に失敗した場合
     * @throws InterruptedException ダウンロード処理中にスレッドが割り込まれた場合
     * @throws IllegalArgumentException ダウンロード条件が不正な場合
     */
    public WeatherDownload download(WeatherDownloadForm form)
            throws IOException, InterruptedException {
        return download(form, JmaObsdlClient.TOKYO_STATION_NUMBER, "tokyo_weather");
    }

    /**
     * 指定した観測所を対象に、入力フォームの期間・気象項目でデータを取得する。
     *
     * @param form 開始日、終了日、気象項目を含むダウンロード条件
     * @param stationNumber 気象庁の観測所番号。英字1文字と数字4桁以上を指定する
     * @return 取得したCSVまたはZIPとファイル名を含むダウンロード結果
     * @throws IOException 気象庁OBS/DLとの通信または出力データの生成に失敗した場合
     * @throws InterruptedException ダウンロード処理中にスレッドが割り込まれた場合
     * @throws IllegalArgumentException 観測所番号またはダウンロード条件が不正な場合
     */
    public WeatherDownload download(WeatherDownloadForm form, String stationNumber)
            throws IOException, InterruptedException {
        if (stationNumber == null || !stationNumber.matches("[a-zA-Z][0-9]{4,5}")) {
            throw new IllegalArgumentException("観測所を選択してください");
        }
        return download(form, stationNumber, "jma_weather_" + stationNumber);
    }

    /**
     * 指定した観測所・ファイル名接頭辞で取得範囲を分割し、気象データを作成する。
     *
     * @param form 開始日、終了日、気象項目を含むダウンロード条件
     * @param stationNumber 気象庁の観測所番号
     * @param filePrefix 生成ファイル名の接頭辞
     * @return 単一期間の場合はCSV、複数期間の場合はZIPを含むダウンロード結果
     * @throws IOException 気象庁OBS/DLとの通信またはZIP生成に失敗した場合
     * @throws InterruptedException ダウンロード要求間の待機中にスレッドが割り込まれた場合
     * @throws IllegalArgumentException ダウンロード条件が不正な場合
     */
    private WeatherDownload download(
            WeatherDownloadForm form,
            String stationNumber,
            String filePrefix) throws IOException, InterruptedException {
        validate(form);
        List<String> elementCodes = List.copyOf(form.getElementCodes());
        List<DateRange> ranges = splitIntoRanges(form.getStartDate(), form.getEndDate());
        List<CsvPart> csvParts = new ArrayList<>();

        for (int index = 0; index < ranges.size(); index++) {
            DateRange range = ranges.get(index);
            byte[] csv = jmaObsdlClient.downloadCsv(
                    stationNumber, range.start(), range.end(), elementCodes);
            csvParts.add(new CsvPart(range, csv));
            if (index + 1 < ranges.size()) {
                Thread.sleep(REQUEST_PAUSE_MILLIS);
            }
        }

        if (csvParts.size() == 1) {
            DateRange range = csvParts.get(0).range();
            return new WeatherDownload(
                    fileName(filePrefix, range, "csv"),
                    "text/csv",
                    csvParts.get(0).content(),
                    1);
        }

        return new WeatherDownload(
                filePrefix + "_" + form.getStartDate().format(FILE_DATE)
                        + "_" + form.getEndDate().format(FILE_DATE) + ".zip",
                "application/zip",
                createZip(csvParts, filePrefix),
                csvParts.size());
    }

    /**
     * ダウンロード期間、利用可能な日付範囲、気象項目の妥当性を検証する。
     *
     * @param form 開始日、終了日、気象項目を含むダウンロード条件
     * @throws IllegalArgumentException 必須項目、日付範囲、気象項目コード、
     *                                  または気象項目の重複に問題がある場合
     * @throws NullPointerException フォームが{@code null}の場合
     */
    public void validate(WeatherDownloadForm form) {
        if (form.getStartDate() == null || form.getEndDate() == null) {
            throw new IllegalArgumentException("開始日と終了日を入力してください");
        }
        if (form.getStartDate().isBefore(WeatherDownloadForm.earliestTokyoData())) {
            throw new IllegalArgumentException("1875年6月1日以降を指定してください");
        }
        if (form.getEndDate().isAfter(WeatherDownloadForm.latestAvailableDate())) {
            throw new IllegalArgumentException("終了日は昨日までの日付を指定してください");
        }
        if (form.getStartDate().isAfter(form.getEndDate())) {
            throw new IllegalArgumentException("開始日は終了日以前にしてください");
        }
        if (form.getElementCodes() == null || form.getElementCodes().isEmpty()) {
            throw new IllegalArgumentException("気象項目を1つ以上選択してください");
        }
        form.getElementCodes().forEach(WeatherElement::fromCode);
        if (form.getElementCodes().stream().distinct().count() != form.getElementCodes().size()) {
            throw new IllegalArgumentException("同じ気象項目を重複して指定できません");
        }
    }

    /**
     * 指定期間を気象庁へ一度に要求できる最大期間単位で分割する。
     *
     * @param startDate 気象データ取得開始日
     * @param endDate 気象データ取得終了日
     * @return 開始日昇順の分割取得期間一覧
     * @throws IllegalArgumentException 開始日または終了日が{@code null}、
     *                                  または開始日が終了日より後の場合
     */
    private List<DateRange> splitIntoRanges(LocalDate startDate, LocalDate endDate) {
        List<DateRange> ranges = new ArrayList<>();
        LocalDate currentStart = startDate;
        while (!currentStart.isAfter(endDate)) {
            LocalDate currentEnd = currentStart.plusYears(MAX_CHUNK_YEARS).minusDays(1);
            if (currentEnd.isAfter(endDate)) {
                currentEnd = endDate;
            }
            ranges.add(new DateRange(currentStart, currentEnd));
            currentStart = currentEnd.plusDays(1);
        }
        return ranges;
    }

    /**
     * 分割取得したCSV群を、日付ごとのファイルを含むZIPへ変換する。
     *
     * @param csvParts 期間ごとのCSV本文と取得範囲
     * @param filePrefix 各CSVファイル名へ付ける接頭辞
     * @return UTF-8ファイル名を持つZIP形式のバイト配列
     * @throws IOException ZIP出力ストリームへの書き込みに失敗した場合
     */
    private byte[] createZip(List<CsvPart> csvParts, String filePrefix) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer, StandardCharsets.UTF_8)) {
            for (CsvPart part : csvParts) {
                zip.putNextEntry(new ZipEntry(fileName(filePrefix, part.range(), "csv")));
                zip.write(part.content());
                zip.closeEntry();
            }
        }
        return buffer.toByteArray();
    }

    /**
     * 接頭辞、取得期間、拡張子からダウンロードファイル名を生成する。
     *
     * @param prefix ファイル名の接頭辞
     * @param range CSVを取得した開始日と終了日
     * @param extension ファイル拡張子。{@code csv}または{@code zip}を想定する
     * @return {@code 接頭辞_開始日_終了日.拡張子}形式のファイル名
     */
    private String fileName(String prefix, DateRange range, String extension) {
        return prefix + "_" + range.start().format(FILE_DATE)
                + "_" + range.end().format(FILE_DATE) + "." + extension;
    }

    /**
     * 気象データを取得した期間を保持する。
     *
     * @param start 取得開始日
     * @param end 取得終了日
     */
    private record DateRange(LocalDate start, LocalDate end) {
    }

    /**
     * 期間ごとの取得結果となるCSV本文と取得範囲を保持する。
     *
     * @param range このCSVを取得した期間
     * @param content ZIPへ格納するCSV本文
     */
    private record CsvPart(DateRange range, byte[] content) {
    }
}
