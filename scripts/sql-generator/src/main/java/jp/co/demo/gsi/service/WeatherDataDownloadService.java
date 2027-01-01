package jp.co.demo.gsi.service;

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

import jp.co.demo.gsi.model.WeatherDownloadForm;
import jp.co.demo.gsi.model.WeatherElement;

@Service
public class WeatherDataDownloadService {

    private static final int MAX_CHUNK_YEARS = 40;
    private static final long REQUEST_PAUSE_MILLIS = 1000;
    private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.BASIC_ISO_DATE;

    private final JmaObsdlClient jmaObsdlClient;

    /**
     * インスタンスを初期化する。
     */
    public WeatherDataDownloadService(JmaObsdlClient jmaObsdlClient) {
        this.jmaObsdlClient = jmaObsdlClient;
    }

    /**
     * 対象データをダウンロードする。
     */
    public WeatherDownload download(WeatherDownloadForm form)
            throws IOException, InterruptedException {
        /**
         * 対象データをダウンロードする。
         */
        return download(form, JmaObsdlClient.TOKYO_STATION_NUMBER, "tokyo_weather");
    }

    /**
     * 対象データをダウンロードする。
     */
    public WeatherDownload download(WeatherDownloadForm form, String stationNumber)
            throws IOException, InterruptedException {
        if (stationNumber == null || !stationNumber.matches("[a-zA-Z][0-9]{4,5}")) {
            throw new IllegalArgumentException("観測所を選択してください");
        }
        /**
         * 対象データをダウンロードする。
         */
        return download(form, stationNumber, "jma_weather_" + stationNumber);
    }

    /**
     * 対象データをダウンロードする。
     */
    private WeatherDownload download(
            WeatherDownloadForm form,
            String stationNumber,
            String filePrefix) throws IOException, InterruptedException {
        /**
         * 指定処理を実行する。
         */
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
                /**
                 * 対象データを生成する。
                 */
                createZip(csvParts, filePrefix),
                csvParts.size());
    }

    /**
     * 指定処理を実行する。
     */
    private void validate(WeatherDownloadForm form) {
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
     * 指定処理を実行する。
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
     * 対象データを生成する。
     */
    private byte[] createZip(List<CsvPart> csvParts, String filePrefix) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        /**
         * リソースを確保し、処理後に解放する。
         */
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
     * 指定処理を実行する。
     */
    private String fileName(String prefix, DateRange range, String extension) {
        return prefix + "_" + range.start().format(FILE_DATE)
                + "_" + range.end().format(FILE_DATE) + "." + extension;
    }

    /**
     * 指定処理を実行する。
     */
    private record DateRange(LocalDate start, LocalDate end) {
    }

    /**
     * 指定処理を実行する。
     */
    private record CsvPart(DateRange range, byte[] content) {
    }
}

