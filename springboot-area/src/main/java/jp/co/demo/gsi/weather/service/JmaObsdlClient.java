package jp.co.demo.gsi.weather.service;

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

        /**
         * 東京の代表観測所として既定で使用する観測所番号。
         */
        public static final String TOKYO_STATION_NUMBER = "s47662";

        // 気象庁OBS/DLへのCSVダウンロード先とHTTP Referer。
        private static final URI DOWNLOAD_URI = URI.create("https://www.data.jma.go.jp/risk/obsdl/show/table");
        private static final URI REFERER_URI = URI.create("https://www.data.jma.go.jp/risk/obsdl/index.php");

        // 接続とリクエストのタイムアウト秒。
        private static final int CONNECT_TIMEOUT_SECONDS = 20;
        private static final int REQUEST_TIMEOUT_SECONDS = 90;

        // 成功として扱うHTTPステータスコードの範囲。
        private static final int HTTP_MIN_SUCCESS_STATUS = 200;
        private static final int HTTP_MAX_EXCLUSIVE_STATUS = 300;

        // 気象庁に送信する観測所番号の入力形式。
        private static final String STATION_NUMBER_PATTERN = "[a-zA-Z][0-9]{4,5}";

        // 気象庁リクエストで繰り返し使用するフラグ値。
        private static final String ONE = "1";
        private static final String ZERO = "0";
        private static final String TRUE = "true";

        // リクエストヘッダーに指定する内容。
        private static final String ACCEPT_HEADER_VALUE = "text/html,application/xhtml+xml";
        private static final String FORM_CONTENT_TYPE = "application/x-www-form-urlencoded";
        private static final String USER_AGENT = "GsiAreaWeatherDownloader/1.0";

        // 気象庁リクエストで使用する固定のオプションと空リスト。
        private static final String OBSERVATION_OPTION = "{\"list\":[\"obs\"],\"nyear\":0}";
        private static final String EMPTY_JMA_LIST = "[]";

        private final HttpClient httpClient;
        private final URI downloadUri;

        /**
         * 気象庁OBS/DLクライアントを既定のタイムアウト、リダイレクト設定、
         * ダウンロードURLで初期化する。
         *
         * <p>接続タイムアウトは20秒、リクエストタイムアウトは別メソッドで
         * 90秒に設定する。</p>
         */
        public JmaObsdlClient() {
                this(HttpClient.newBuilder()
                                .connectTimeout(Duration.ofSeconds(CONNECT_TIMEOUT_SECONDS))
                                .followRedirects(HttpClient.Redirect.NORMAL)
                                .build(), DOWNLOAD_URI);
        }

        /**
         * テストまたは代替設定向けに、HTTPクライアントとダウンロードURLを直接設定する。
         *
         * @param httpClient CSV取得に使用するHTTPクライアント
         * @param downloadUri 気象庁OBS/DLのCSV取得先
         */
        JmaObsdlClient(HttpClient httpClient, URI downloadUri) {
                this.httpClient = httpClient;
                this.downloadUri = downloadUri;
        }

        /**
         * 東京の代表観測所を対象に、指定期間の観測データCSVを取得する。
         *
         * @param startDate CSV取得開始日
         * @param endDate CSV取得終了日
         * @param elementCodes 気象庁で取得する気象項目コードの一覧
         * @return 気象庁から取得したCSVのバイト配列
         * @throws IOException 気象庁への通信に失敗した場合、またはCSV添付応答ではない場合
         * @throws InterruptedException 気象庁へのHTTP通信が中断された場合
         * @throws IllegalArgumentException 観測所番号または取得条件が不正な場合
         */
        public byte[] downloadCsv(LocalDate startDate, LocalDate endDate, List<String> elementCodes)
                        throws IOException, InterruptedException {
                return downloadCsv(TOKYO_STATION_NUMBER, startDate, endDate, elementCodes);
        }

        /**
         * 指定した観測所、期間、気象項目で気象庁の観測データCSVを取得する。
         *
         * <p>気象庁に送信するフォームパラメーターを組み立て、
         * application/x-www-form-urlencoded形式のHTTP POSTリクエストを送信する。
         * HTTPステータスとContent-Dispositionヘッダーを検証し、
         * 添付ファイルとして返されたCSVのみを成功として扱う。</p>
         *
         * @param stationNumber 気象庁の観測所番号。英字1文字と数字4桁以上を指定する
         * @param startDate CSV取得開始日
         * @param endDate CSV取得終了日
         * @param elementCodes 気象庁で取得する気象項目コードの一覧
         * @return 気象庁が添付ファイルとして返したCSVのバイト配列
         * @throws IOException HTTPステータスが成功範囲外の場合、
         *                     添付ファイル応答ではない場合、または通信に失敗した場合
         * @throws InterruptedException 気象庁へのHTTP通信が中断された場合
         * @throws IllegalArgumentException 観測所番号の形式が不正な場合
         */
        public byte[] downloadCsv(
                        String stationNumber,
                        LocalDate startDate,
                        LocalDate endDate,
                        List<String> elementCodes) throws IOException, InterruptedException {
                if (stationNumber == null || !stationNumber.matches(STATION_NUMBER_PATTERN)) {
                        throw new IllegalArgumentException("観測所を選択してください");
                }
                Map<String, String> parameters = createParameters(stationNumber, startDate, endDate, elementCodes);
                String body = parameters.entrySet().stream()
                                .map(entry -> encode(entry.getKey()) + "=" + encode(entry.getValue()))
                                .collect(Collectors.joining("&"));

                HttpRequest request = HttpRequest.newBuilder(downloadUri)
                                .timeout(Duration.ofSeconds(REQUEST_TIMEOUT_SECONDS))
                                .header("Accept", ACCEPT_HEADER_VALUE)
                                .header("Content-Type", FORM_CONTENT_TYPE)
                                .header("Referer", REFERER_URI.toString())
                                .header("User-Agent", USER_AGENT)
                                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                                .build();

                HttpResponse<byte[]> response = httpClient.send(
                                request, HttpResponse.BodyHandlers.ofByteArray());
                String disposition = response.headers()
                                .firstValue("Content-Disposition")
                                .orElse("");
                if (response.statusCode() < HTTP_MIN_SUCCESS_STATUS
                                || response.statusCode() >= HTTP_MAX_EXCLUSIVE_STATUS
                                || !disposition.trim().toLowerCase().startsWith("attachment")) {
                        throw new IOException(
                                        "気象庁のCSV取得に失敗しました (HTTP " + response.statusCode() + ")");
                }
                return response.body();
        }

        /**
         * 気象庁OBS/DLへ送信するフォームパラメーターを組み立てる。
         *
         * @param stationNumber 気象庁の観測所番号
         * @param startDate CSV取得開始日
         * @param endDate CSV取得終了日
         * @param elementCodes 気象庁で取得する気象項目コードの一覧
         * @return URLエンコード前の気象庁フォームパラメーター
         * @throws NullPointerException 必須パラメーターまたは気象項目一覧が{@code null}の場合
         */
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
                parameters.put("aggrgPeriod", ONE);
                parameters.put("elementNumList", elementNumList);
                parameters.put("interAnnualType", ONE);
                parameters.put("ymdList", "[" + ymdList + "]");
                parameters.put("option", OBSERVATION_OPTION);
                parameters.put("downloadFlag", TRUE);
                parameters.put("rmkFlag", ONE);
                parameters.put("disconnectFlag", ONE);
                parameters.put("youbiFlag", ZERO);
                parameters.put("fukenFlag", ZERO);
                parameters.put("kijiFlag", ZERO);
                parameters.put("csvFlag", ONE);
                parameters.put("jikantaiFlag", ZERO);
                parameters.put("jikantaiList", EMPTY_JMA_LIST);
                parameters.put("ymdLiteral", ONE);
                return parameters;
        }

        /**
         * JSON文字列内でバックスラッシュと二重引用符をエスケープする。
         *
         * @param value エスケープ対象の文字列
         * @return JSON文字列用にエスケープした文字列
         */
        private String escapeJson(String value) {
                return value.replace("\\", "\\\\").replace("\"", "\\\"");
        }

        /**
         * 値を二重引用符で囲んだJSON文字列へ変換する。
         *
         * @param value JSON文字列へ変換する値
         * @return 二重引用符で囲んだJSON文字列
         */
        private String jsonString(String value) {
                return "\"" + escapeJson(value) + "\"";
        }

        /**
         * フォームパラメーターのキーまたは値をUTF-8でURLエンコードする。
         *
         * @param value エンコード対象の文字列
         * @return UTF-8でURLエンコードした文字列
         * @throws NullPointerException 値が{@code null}の場合
         */
        private String encode(String value) {
                return URLEncoder.encode(value, StandardCharsets.UTF_8);
        }
}

