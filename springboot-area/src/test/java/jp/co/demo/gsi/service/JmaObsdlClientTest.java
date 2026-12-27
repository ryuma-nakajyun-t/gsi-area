package jp.co.demo.gsi.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JmaObsdlClientTest {

        private HttpServer server;
        private String requestBody;
        private JmaObsdlClient client;

        @BeforeEach
        void startStubServer() throws IOException {
                server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
                server.createContext("/risk/obsdl/show/table", exchange -> {
                        requestBody = new String(
                                        exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                        exchange.getResponseHeaders().add(
                                        "Content-Disposition", "attachment; filename=\"data.csv\"");
                        byte[] csv = "csv-data".getBytes(StandardCharsets.UTF_8);
                        exchange.sendResponseHeaders(200, csv.length);
                        exchange.getResponseBody().write(csv);
                        exchange.close();
                });
                server.start();
                client = new JmaObsdlClient(
                                HttpClient.newHttpClient(),
                                URI.create("http://127.0.0.1:" + server.getAddress().getPort()
                                                + "/risk/obsdl/show/table"));
        }

        @AfterEach
        void stopStubServer() {
                server.stop(0);
        }

        @Test
        void postsJmaRequestParametersAndReturnsCsvBytes() throws Exception {
                byte[] csv = client.downloadCsv(
                                LocalDate.of(2025, 1, 1),
                                LocalDate.of(2026, 12, 11),
                                java.util.List.of("201", "101"));

                assertEquals("csv-data", new String(csv, StandardCharsets.UTF_8));
                Map<String, String> parameters = Arrays.stream(requestBody.split("&"))
                                .map(pair -> pair.split("=", 2))
                                .collect(Collectors.toMap(
                                                pair -> URLDecoder.decode(pair[0], StandardCharsets.UTF_8),
                                                pair -> URLDecoder.decode(pair[1], StandardCharsets.UTF_8)));
                assertEquals("[\"s47662\"]", parameters.get("stationNumList"));
                assertEquals("[\"2025\",\"2026\",\"1\",\"12\",\"1\",\"11\"]",
                                parameters.get("ymdList"));
                assertEquals("[[\"201\",\"\"],[\"101\",\"\"]]", parameters.get("elementNumList"));
                assertEquals("{\"list\":[\"obs\"],\"nyear\":0}", parameters.get("option"));
                assertEquals("true", parameters.get("downloadFlag"));
        }

        @Test
        void postsTheRequestedStationForNationalDownloads() throws Exception {
                client.downloadCsv(
                                "a0024",
                                LocalDate.of(2025, 1, 1),
                                LocalDate.of(2025, 1, 2),
                                java.util.List.of("201"));

                Map<String, String> parameters = Arrays.stream(requestBody.split("&"))
                                .map(pair -> pair.split("=", 2))
                                .collect(Collectors.toMap(
                                                pair -> URLDecoder.decode(pair[0], StandardCharsets.UTF_8),
                                                pair -> URLDecoder.decode(pair[1], StandardCharsets.UTF_8)));
                assertEquals("[\"a0024\"]", parameters.get("stationNumList"));
        }
}
