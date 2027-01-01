package jp.co.demo.gsi.weather.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import jp.co.demo.gsi.weather.model.WeatherRegion;
import jp.co.demo.gsi.weather.model.WeatherStation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JmaStationCatalogClientTest {

    private HttpServer server;
    private String requestBody;
    private JmaStationCatalogClient client;

    // 事前準備
    /**
     * 指定処理を実行する。
     */
    @BeforeEach
    void startStubServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/stations", exchange -> {
            requestBody = new String(
                    exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String response = requestBody.contains("pd=00")
                    ? """
                            {"view":"prefecture","prefTable":[[
                              {"type":"pref","prid":11,"name":"宗谷"},
                              {"type":"pref","prid":99,"name":"南極"}
                            ]]}
                            """
                    : """
                            {"view":"stationMap","markers":[
                              {"kind":"station","stid":"s47401","stname":"稚内","ended":false},
                              {"kind":"station","stid":"s47401","stname":"稚内","ended":false},
                              {"kind":"station","stid":"a0024","stname":"天塩","ended":false},
                              {"kind":"station","stid":"s47499","stname":"終了地点","ended":true},
                              {"kind":"prefecture","stid":"11","stname":"他地域","ended":false}
                            ]}
                            """;
            byte[] body = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        client = new JmaStationCatalogClient(
                HttpClient.newHttpClient(),
                
                /**
                 * 指定処理を実行する。
                 */
                new ObjectMapper(),
                URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/stations"));
    }

    // 後始末
    /**
     * 指定処理を実行する。
     */
    @AfterEach
    void stopStubServer() {
        server.stop(0);
    }

    /**
     * 指定処理を実行する。
     */
    @Test
    void returnsNationalRegionsWithoutAntarctica() throws Exception {
        // 事前準備
        
        // 検証
        assertEquals(
                List.of(new WeatherRegion("11", "宗谷")),
                client.findRegions());
        
        // 検証
        assertEquals("pd=00&format=json", requestBody);
    }

    /**
     * 指定処理を実行する。
     */
    @Test
    void returnsEachActiveStationOnce() throws Exception {
        // 事前準備
        // 検証
        assertEquals(
                List.of(
                        /**
                         * 指定処理を実行する。
                         */
                        new WeatherStation("s47401", "稚内", "11"),
                        /**
                         * 指定処理を実行する。
                         */
                        new WeatherStation("a0024", "天塩", "11")),
                client.findStations("11"));
        // 検証
        assertEquals("pd=11&format=json", requestBody);
    }
}

