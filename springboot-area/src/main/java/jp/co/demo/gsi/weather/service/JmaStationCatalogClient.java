package jp.co.demo.gsi.weather.service;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jp.co.demo.gsi.weather.model.WeatherRegion;
import jp.co.demo.gsi.weather.model.WeatherStation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 気象庁が公開する地域・観測所の一覧を取得するクライアント。
 */
@Component
public class JmaStationCatalogClient {

    private static final URI STATION_URI = URI.create("https://www.data.jma.go.jp/risk/obsdl/top/station");

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final URI stationUri;

    /**
     * 気象庁の観測地点一覧クライアントを既定設定で初期化する。
     *
     * @param objectMapper 気象庁から取得したJSONを解析するマッピングクラス
     */
    @Autowired
    public JmaStationCatalogClient(ObjectMapper objectMapper) {
        this(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(20))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build(),
                objectMapper,
                STATION_URI);
    }

    /**
     * テストまたは代替設定向けに、HTTPクライアントと観測地点URLを直接設定する。
     *
     * @param httpClient 気象庁へリクエストを送信するHTTPクライアント
     * @param objectMapper 気象庁のレスポンスJSONを解析するマッピングクラス
     * @param stationUri 観測地域・観測所一覧を取得するURL
     */
    JmaStationCatalogClient(
            HttpClient httpClient,
            ObjectMapper objectMapper,
            URI stationUri) {
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
        this.stationUri = stationUri;
    }

    /**
     * 気象庁から都道府県単位の観測地域一覧を取得する。
     *
     * @return 二桁の地域コードと地域名を持つ一覧
     * @throws IOException 気象庁との通信に失敗した場合、または一覧形式が想定外の場合
     * @throws InterruptedException 気象庁へのHTTP通信が中断された場合
     */
    public List<WeatherRegion> findRegions() throws IOException, InterruptedException {
        JsonNode response = fetch("00");
        if (!"prefecture".equals(response.path("view").asText())) {
            throw new IOException("気象庁の地域一覧の形式が想定と異なります");
        }
        Map<String, WeatherRegion> regions = new LinkedHashMap<>();
        for (JsonNode row : response.path("prefTable")) {
            for (JsonNode cell : row) {
                if (!"pref".equals(cell.path("type").asText())) {
                    continue;
                }
                String id = regionId(cell.path("prid"));
                if ("99".equals(id)) {
                    continue;
                }
                regions.putIfAbsent(id, new WeatherRegion(id, cell.path("name").asText()));
            }
        }
        if (regions.isEmpty()) {
            throw new IOException("気象庁の地域一覧に観測地域がありません");
        }
        return List.copyOf(regions.values());
    }

    /**
     * 指定した地域に属する、現在利用可能な観測所一覧を取得する。
     *
     * @param regionId 地域コード。2桁の数字で指定する
     * @return 観測所コード、観測所名、地域コードを持つ一覧
     * @throws IOException 気象庁との通信に失敗した場合、または一覧形式が想定外の場合
     * @throws InterruptedException 気象庁へのHTTP通信が中断された場合
     * @throws IllegalArgumentException 地域コードが2桁の数字でない場合
     */
    public List<WeatherStation> findStations(String regionId)
            throws IOException, InterruptedException {
        if (regionId == null || !regionId.matches("[0-9]{2}")) {
            throw new IllegalArgumentException("地域を選択してください");
        }

        JsonNode response = fetch(regionId);
        if (!"stationMap".equals(response.path("view").asText())) {
            throw new IOException("気象庁の観測地点一覧の形式が想定と異なります");
        }
        Map<String, WeatherStation> stations = new LinkedHashMap<>();
        for (JsonNode marker : response.path("markers")) {
            String stationId = marker.path("stid").asText();
            if (!"station".equals(marker.path("kind").asText())
                    || marker.path("ended").asBoolean()
                    || stationId.isBlank()) {
                continue;
            }
            stations.putIfAbsent(
                    stationId,
                    new WeatherStation(
                            stationId,
                            marker.path("stname").asText(),
                            regionId));
        }
        return List.copyOf(stations.values());
    }

    /**
     * 地域コードを指定して気象庁の観測地点一覧JSONを取得する。
     *
     * @param regionId 取得対象の地域コード
     * @return 気象庁のレスポンスJSON
     * @throws IOException HTTP通信に失敗した場合、またはステータスが成功範囲外の場合
     * @throws InterruptedException HTTP通信が中断された場合
     */
    private JsonNode fetch(String regionId) throws IOException, InterruptedException {
        String body = "pd=" + encode(regionId) + "&format=json";
        HttpRequest request = HttpRequest.newBuilder(stationUri)
                .timeout(Duration.ofSeconds(30))
                .header("Accept", "application/json")
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Referer", "https://www.data.jma.go.jp/risk/obsdl/index.php")
                .header("User-Agent", "GsiAreaWeatherDownloader/1.0")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
        HttpResponse<byte[]> response = httpClient.send(
                request, HttpResponse.BodyHandlers.ofByteArray());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IOException(
                    "気象庁の観測地点一覧を取得できませんでした (HTTP "
                            + response.statusCode() + ")");
        }
        return objectMapper.readTree(response.body());
    }

    /**
     * JSONの地域コードを表示用の2桁文字列へ正規化する。
     *
     * @param value 数値または文字列の地域コード
     * @return 2桁を基準にした地域コード
     */
    private String regionId(JsonNode value) {
        if (value.isNumber()) {
            return String.format(Locale.ROOT, "%02d", value.asInt());
        }
        return value.asText();
    }

    /**
     * フォーム値をUTF-8でURLエンコードする。
     *
     * @param value エンコード対象の文字列
     * @return URLエンコード済み文字列
     */
    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}

