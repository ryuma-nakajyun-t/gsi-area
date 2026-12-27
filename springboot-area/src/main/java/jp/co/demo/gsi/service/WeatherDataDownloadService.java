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

/**
 * 気象庁の観測データを期間分割して取得し、CSVまたはZIPへまとめるサービス。
 */
@Service
public class WeatherDataDownloadService {

    private static final int MAX_CHUNK_YEARS = 40;
    private static final long REQUEST_PAUSE_MILLIS = 1000;
    private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.BASIC_ISO_DATE;

    private final JmaObsdlClient jmaObsdlClient;

    public WeatherDataDownloadService(JmaObsdlClient jmaObsdlClient) {
        this.jmaObsdlClient = jmaObsdlClient;
    }

    public WeatherDownload download(WeatherDownloadForm form)
            throws IOException, InterruptedException {
        return download(form, JmaObsdlClient.TOKYO_STATION_NUMBER, "tokyo_weather");
    }

    public WeatherDownload download(WeatherDownloadForm form, String stationNumber)
            throws IOException, InterruptedException {
        if (stationNumber == null || !stationNumber.matches("[a-zA-Z][0-9]{4,5}")) {
            throw new IllegalArgumentException("観測所を選択してください");
        }
        return download(form, stationNumber, "jma_weather_" + stationNumber);
    }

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

    private List<DateRange> splitIntoRanges(LocalDate startDate, LocalDate endDate) {
        // 気象庁への一度のリクエスト負荷を抑えるため、期間を最大40年単位に分割する。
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

    private String fileName(String prefix, DateRange range, String extension) {
        return prefix + "_" + range.start().format(FILE_DATE)
                + "_" + range.end().format(FILE_DATE) + "." + extension;
    }

    private record DateRange(LocalDate start, LocalDate end) {
    }

    private record CsvPart(DateRange range, byte[] content) {
    }
}
