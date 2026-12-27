package jp.co.demo.gsi.service;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

/**
 * 気象庁Obs/DLの観測データCSVをHTTPで取得するクライアント。
 */
@Component
public class JmaObsdlClient {

        public static final String TOKYO_STATION_NUMBER = "s47662";

        private static final URI DOWNLOAD_URI = URI.create("https://www.data.jma.go.jp/risk/obsdl/show/table");

        private final HttpClient httpClient;
        private final URI downloadUri;

        public JmaObsdlClient() {
                this(HttpClient.newBuilder()
                                .connectTimeout(Duration.ofSeconds(20))
                                .followRedirects(HttpClient.Redirect.NORMAL)
                                .build(), DOWNLOAD_URI);
        }

        JmaObsdlClient(HttpClient httpClient, URI downloadUri) {
                this.httpClient = httpClient;
                this.downloadUri = downloadUri;
        }

        public byte[] downloadCsv(LocalDate startDate, LocalDate endDate, List<String> elementCodes)
                        throws IOException, InterruptedException {
                return downloadCsv(TOKYO_STATION_NUMBER, startDate, endDate, elementCodes);
        }

        public byte[] downloadCsv(
                        String stationNumber,
                        LocalDate startDate,
                        LocalDate endDate,
                        List<String> elementCodes) throws IOException, InterruptedException {
                if (stationNumber == null || !stationNumber.matches("[a-zA-Z][0-9]{4,5}")) {
                        throw new IllegalArgumentException("観測所を選択してください");
                }
                Map<String, String> parameters = createParameters(stationNumber, startDate, endDate, elementCodes);
                String body = parameters.entrySet().stream()
                                .map(entry -> encode(entry.getKey()) + "=" + encode(entry.getValue()))
                                .collect(Collectors.joining("&"));

                HttpRequest request = HttpRequest.newBuilder(downloadUri)
                                .timeout(Duration.ofSeconds(90))
                                .header("Accept", "text/html,application/xhtml+xml")
                                .header("Content-Type", "application/x-www-form-urlencoded")
                                .header("Referer", "https://www.data.jma.go.jp/risk/obsdl/index.php")
                                .header("User-Agent", "GsiAreaWeatherDownloader/1.0")
                                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                                .build();

                HttpResponse<byte[]> response = httpClient.send(
                                request, HttpResponse.BodyHandlers.ofByteArray());
                String disposition = response.headers()
                                .firstValue("Content-Disposition")
                                .orElse("");
                if (response.statusCode() < 200
                                || response.statusCode() >= 300
                                || !disposition.trim().toLowerCase().startsWith("attachment")) {
                        throw new IOException(
                                        "気象庁のCSV取得に失敗しました (HTTP " + response.statusCode() + ")");
                }
                return response.body();
        }

        private Map<String, String> createParameters(
                        String stationNumber,
                        LocalDate startDate,
                        LocalDate endDate,
                        List<String> elementCodes) {
                String elementNumList = elementCodes.stream()
                                .map(code -> "[\"" + escapeJson(code) + "\",\"\"]")
                                .collect(Collectors.joining(",", "[", "]"));
                String ymdList = String.join(
                                ",",
                                jsonString(Integer.toString(startDate.getYear())),
                                jsonString(Integer.toString(endDate.getYear())),
                                jsonString(Integer.toString(startDate.getMonthValue())),
                                jsonString(Integer.toString(endDate.getMonthValue())),
                                jsonString(Integer.toString(startDate.getDayOfMonth())),
                                jsonString(Integer.toString(endDate.getDayOfMonth())));

                Map<String, String> parameters = new LinkedHashMap<>();
                parameters.put("stationNumList", "[\"" + escapeJson(stationNumber) + "\"]");
                parameters.put("aggrgPeriod", "1");
                parameters.put("elementNumList", elementNumList);
                parameters.put("interAnnualType", "1");
                parameters.put("ymdList", "[" + ymdList + "]");
                parameters.put("option", "{\"list\":[\"obs\"],\"nyear\":0}");
                parameters.put("downloadFlag", "true");
                parameters.put("rmkFlag", "1");
                parameters.put("disconnectFlag", "1");
                parameters.put("youbiFlag", "0");
                parameters.put("fukenFlag", "0");
                parameters.put("kijiFlag", "0");
                parameters.put("csvFlag", "1");
                parameters.put("jikantaiFlag", "0");
                parameters.put("jikantaiList", "[]");
                parameters.put("ymdLiteral", "1");
                return parameters;
        }

        private String escapeJson(String value) {
                return value.replace("\\", "\\\\").replace("\"", "\\\"");
        }

        private String jsonString(String value) {
                return "\"" + escapeJson(value) + "\"";
        }

        private String encode(String value) {
                return URLEncoder.encode(value, StandardCharsets.UTF_8);
        }
}
