package jp.co.demo.gsi.area.client;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashSet;
import java.util.Set;

import jp.co.demo.gsi.area.parser.GsiAreaCsvParser;
import org.springframework.stereotype.Component;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

/**
 * 国土地理院の面積調ページから指定日の公式CSVを取得し、出典情報を提供するクライアント。
 */
@Component
public class GsiAreaSourceClient {

    private static final String HISTORY_PAGE = "https://www.gsi.go.jp/KOKUJYOHO/OLD-MENCHO-title.htm";
    private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.BASIC_ISO_DATE;

    private final HttpClient httpClient;
    private final GsiAreaCsvParser csvParser;

    /**
     * CSVの日付判定に使用するパーサーを指定してクライアントを生成する。
     *
     * @param csvParser CSVに指定日のデータが含まれるか判定するパーサー
     */
    public GsiAreaSourceClient(GsiAreaCsvParser csvParser) {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(20))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        this.csvParser = csvParser;
    }

    /**
     * 国土地理院の掲載ページを調べ、指定日のデータ列を含むCSVを取得する。
     *
     * @param surveyDate 取得対象の面積調査日
     * @return CSV本文とCSVのURL
     * @throws IOException          ページまたはCSVの取得に失敗した場合、または対象CSVが見つからない場合
     * @throws InterruptedException HTTP通信が中断された場合
     */
    public SourceDataset findCsvForDate(LocalDate surveyDate) throws IOException, InterruptedException {
        String pageHtml = getText(HISTORY_PAGE);
        Document page = Jsoup.parse(pageHtml, HISTORY_PAGE);
        Set<String> csvUrls = new LinkedHashSet<>();

        page.select("a[href]").forEach(link -> {
            String href = link.absUrl("href");
            if (href.contains("_mencho.csv")) {
                csvUrls.add(href);
            }
        });

        if (csvUrls.isEmpty()) {
            throw new IOException("国土地理院のページに面積CSVへのリンクがありません");
        }

        for (String csvUrl : csvUrls) {
            String csv = getText(csvUrl);
            if (csvParser.containsSurveyDate(csv, surveyDate)) {
                return new SourceDataset(csv, csvUrl);
            }
        }
        throw new IOException("指定日 " + surveyDate + " を含む面積CSVが見つかりません");
    }

    /**
     * 指定日の面積調PDFの出典URLを返す。
     *
     * @param surveyDate 面積調査日
     * @return PDFのURL
     */
    public String pdfUrl(LocalDate surveyDate) {
        return "https://www.gsi.go.jp/KOKUJYOHO/MENCHO/backnumber/GSI-menseki"
                + FILE_DATE.format(surveyDate)
                + ".pdf";
    }

    /**
     * 指定日の面積調に用いる出典名を返す。
     *
     * @param surveyDate 面積調査日
     * @return 和暦を含む出典名
     */
    public String sourceName(LocalDate surveyDate) {
        int reiwaYear = surveyDate.getYear() - 2018;
        return "令和" + reiwaYear + "年全国都道府県市区町村別面積調"
                + "（令和" + reiwaYear + "年"
                + surveyDate.getMonthValue() + "月"
                + surveyDate.getDayOfMonth() + "日時点）";
    }

    /**
     * 指定URLへGETし、成功応答のUTF-8本文を返す。
     *
     * @param url 取得先URL
     * @return HTTP応答本文
     * @throws IOException HTTPステータスが成功範囲外の場合
     * @throws InterruptedException HTTP通信が中断された場合
     */
    private String getText(String url) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(45))
                .header("User-Agent", "GsiAreaSqlGenerator/1.0")
                .GET()
                .build();
        HttpResponse<String> response = httpClient.send(
                request, HttpResponse.BodyHandlers.ofString(java.nio.charset.StandardCharsets.UTF_8));
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IOException("HTTP " + response.statusCode() + " while fetching " + url);
        }
        return response.body();
    }

    /**
     * 取得したCSVと、その取得元URLを保持する。
     *
     * @param csv    CSV本文
     * @param csvUrl CSVの取得元URL
     */
    public record SourceDataset(String csv, String csvUrl) {
    }
}

