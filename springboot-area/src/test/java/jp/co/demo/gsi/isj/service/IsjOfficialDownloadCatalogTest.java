package jp.co.demo.gsi.isj.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 公式ダウンロードカタログのフォーム遷移とURL抽出を確認する。
 */
class IsjOfficialDownloadCatalogTest {
    private static final Charset OFFICIAL_CHARSET = Charset.forName("EUC-JP");
    private final List<String> requests = new ArrayList<>();
    private HttpServer server;

    /**
     * 公式CGIの各画面を返すローカルHTTPサーバーを起動する。
     *
     * @throws IOException サーバーを起動できない場合
     */
    // 事前準備
    @BeforeEach
    void startStubServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            requests.add(exchange.getRequestMethod() + " " + path + " "
                    + new String(exchange.getRequestBody().readAllBytes(), OFFICIAL_CHARSET));
            String html = switch (path) {
                case "/_choose_method.cgi" -> "<html>method</html>";
                case "/_view_cities_wards.cgi" -> prefecturePage();
                case "/_choose_files.cgi" -> """
                        <html><table><tr>
                        <td><input type="checkbox" name="chn" value="file-1">
                        <input type="hidden" name="data_kind" value="kind-1"></td>
                        </tr></table></html>
                        """;
                case "/_view_stipulation.cgi" -> """
                        <html><form action="_download_files.cgi">
                        <input type="hidden" name="session" value="stub-session">
                        </form></html>
                        """;
                case "/_download_files.cgi" -> """
                        <html><input onclick="DownLd_isj('x','01000-18.0b.zip',
                        '/isj/dls/data/18.0b/01000-18.0b.zip')"></html>
                        """;
                default -> throw new IllegalArgumentException("Unexpected path: " + path);
            };
            byte[] body = html.getBytes(OFFICIAL_CHARSET);
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=EUC-JP");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    /**
     * ローカルHTTPサーバーを停止する。
     */
    // 後始末
    @AfterEach
    void stopStubServer() {
        server.stop(0);
    }

    /**
     * 条件に応じた公式フォームを順に送り、ZIP直リンクを取り出せる。
     *
     * @throws Exception 公式フォームの模擬遷移に失敗した場合
     */
    @Test
    void followsOfficialFormsAndExtractsZipUrl() throws Exception {
        // 事前準備
        IsjOfficialDownloadCatalog catalog = new IsjOfficialDownloadCatalog(
                URI.create("http://localhost:" + server.getAddress().getPort() + "/"));

        List<IsjOfficialDownloadCatalog.GeneratedZip> files =
                catalog.generateUrls("令和7年", "gaiku", "13");

        // 検証
        assertEquals(List.of(new IsjOfficialDownloadCatalog.GeneratedZip(
                "01000-18.0b.zip",
                "https://nlftp.mlit.go.jp/isj/dls/data/18.0b/01000-18.0b.zip")), files);
        // 検証
        assertEquals(5, requests.size());
        // 検証
        assertTrue(requests.get(2).contains("ac=pref13"));
        // 検証
        assertTrue(requests.get(2).contains("cln=10"));
        // 検証
        assertTrue(requests.get(3).contains("chn=file-1"));
        
        // 検証
        assertTrue(requests.get(4).contains("session=stub-session"));
    }

    /**
     * 公式サイトの選択肢にない年度は通信前に拒否する。
     */
    @Test
    void rejectsUnsupportedSurveyYear() {
        // 事前準備
        IsjOfficialDownloadCatalog catalog = new IsjOfficialDownloadCatalog(
                URI.create("http://localhost:" + server.getAddress().getPort() + "/"));

        
        // 検証
        assertThrows(IllegalArgumentException.class,
                () -> catalog.generateUrls("明治元年", "gaiku", "13"));
        
        // 検証
        assertEquals(0, requests.size());
    }

    
    /**
     * 指定処理を実行する。
     */
    private static String prefecturePage() {
        StringBuilder html = new StringBuilder("<html>");
        for (int code = 1; code <= 47; code++) {
            html.append("<input type=\"checkbox\" name=\"ac\" id=\"ac")
                    .append(String.format("%02d", code))
                    .append("\" value=\"pref")
                    .append(String.format("%02d", code))
                    .append("\">");
        }
        return html.append("</html>").toString();
    }
}

