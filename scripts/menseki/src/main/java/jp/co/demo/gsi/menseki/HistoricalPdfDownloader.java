package jp.co.demo.gsi.menseki;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.ReadableByteChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 国土地理院の過去面積調一覧から本編PDFを取得し、ローカルディレクトリへ保存する。
 * 既存ファイルはPDFヘッダーを検証し、有効な場合は再取得しない。
 */
public final class HistoricalPdfDownloader {

    private static final URI SOURCE_PAGE = URI.create("https://www.gsi.go.jp/KOKUJYOHO/OLD-MENCHO-title.htm");

    private static final String USER_AGENT = "GsiAreaHistoricalPdfDownloader/1.0";

    private static final Pattern HREF = Pattern.compile("(?i)href\\s*=\\s*[\"']([^\"']+)[\"']");

    private static final Pattern PDF_PATH = Pattern.compile("/MENCHO/backnumber/[^/]+\\.pdf$",
            Pattern.CASE_INSENSITIVE);

    /**
     * インスタンス生成を許可しないユーティリティコンストラクター。
     */
    private HistoricalPdfDownloader() {
    }

    /**
     * 過去面積調一覧を取得し、リンク先のPDFをダウンロードまたは一覧表示する。
     * 引数が指定された場合は保存先、{@code --list-only}指定時はダウンロードを行わず一覧を標準出力へ表示する。
     *
     * @param args 保存先パスと、任意の{@code --list-only}オプション
     * @throws Exception 一覧取得、ファイル検証、ダウンロード、保存、割り込みのいずれかに失敗した場合
     */
    public static void main(String[] args) throws Exception {
        // 引数は「保存先」と「一覧表示のみ」の両方を柔軟に受け取る。
        Path projectDirectory = findProjectDirectory();
        boolean listOnly = false;
        Path outputDirectory = projectDirectory.resolve("data").resolve("menseki-pdf");
        for (String arg : args) {
            if ("--list-only".equalsIgnoreCase(arg)) {
                listOnly = true;
            } else if (!arg.isBlank()) {
                outputDirectory = Path.of(arg).toAbsolutePath().normalize();
            }
        }

        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(60))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();

        // 国土地理院の一覧ページから過去面積調PDFへのリンクを抽出する。
        HttpRequest pageRequest = HttpRequest.newBuilder(SOURCE_PAGE)
                .timeout(Duration.ofSeconds(60))
                .header("User-Agent", USER_AGENT)
                .GET()
                .build();
        HttpResponse<String> pageResponse = client.send(
                pageRequest, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (pageResponse.statusCode() < 200 || pageResponse.statusCode() >= 300) {
            throw new IOException("Failed to read source page: HTTP " + pageResponse.statusCode());
        }

        // 同じURLの重複を避けながら、ファイル名とURLを辞書順で保持する。
        Map<String, String> pdfUrls = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        Matcher hrefMatcher = HREF.matcher(pageResponse.body());
        while (hrefMatcher.find()) {
            try {
                URI link = SOURCE_PAGE.resolve(hrefMatcher.group(1));
                if (!"http".equalsIgnoreCase(link.getScheme())
                        && !"https".equalsIgnoreCase(link.getScheme())) {
                    continue;
                }
                String host = link.getHost();
                if (host == null
                        || (!host.equalsIgnoreCase("gsi.go.jp")
                                && !host.toLowerCase().endsWith(".gsi.go.jp"))
                        || !PDF_PATH.matcher(link.getPath()).find()) {
                    continue;
                }

                URI secureUri = new URI("https", link.getUserInfo(), link.getHost(),
                        link.getPort() < 0 ? -1 : link.getPort(), link.getPath(),
                        link.getQuery(), link.getFragment());
                String fileName = Path.of(secureUri.getPath()).getFileName().toString();
                pdfUrls.put(secureUri.toString(), java.net.URLDecoder.decode(
                        fileName, StandardCharsets.UTF_8));
            } catch (URISyntaxException ignored) {
                // リンク不正や相対パスの解決失敗は対象外として無視する。
            }
        }

        if (pdfUrls.isEmpty()) {
            throw new IOException("No historical area-survey PDFs were found on " + SOURCE_PAGE);
        }

        if (listOnly) {
            for (Map.Entry<String, String> entry : pdfUrls.entrySet()) {
                System.out.println(entry.getKey() + "\t" + entry.getValue());
            }
            System.out.println("PDF count: " + pdfUrls.size());
            return;
        }

        Files.createDirectories(outputDirectory);
        int downloaded = 0;
        int skipped = 0;

        // 保存済みPDFはヘッダーを検証し、有効な場合は再ダウンロードしない。
        for (Map.Entry<String, String> entry : pdfUrls.entrySet()) {
            String fileName = entry.getValue();
            Path target = outputDirectory.resolve(fileName);
            if (Files.isRegularFile(target)) {
                if (!isPdfFile(target)) {
                    throw new IOException("Existing file is not a valid PDF; left unchanged: " + target);
                }
                System.out.println("Skip existing: " + fileName);
                skipped++;
                continue;
            }

            Path temporary = outputDirectory.resolve(fileName + "." + ProcessHandle.current().pid()
                    + ".download");
            try {
                System.out.println("Downloading: " + fileName);
                HttpRequest downloadRequest = HttpRequest.newBuilder(URI.create(entry.getKey()))
                        .timeout(Duration.ofSeconds(120))
                        .header("User-Agent", USER_AGENT)
                        .GET()
                        .build();
                HttpResponse<InputStream> response = client.send(
                        downloadRequest, HttpResponse.BodyHandlers.ofInputStream());
                if (response.statusCode() < 200 || response.statusCode() >= 300) {
                    throw new IOException("Download failed: HTTP " + response.statusCode()
                            + " " + entry.getKey());
                }

                try (InputStream input = response.body()) {
                    Files.copy(input, temporary, StandardCopyOption.REPLACE_EXISTING);
                }
                if (!isPdfFile(temporary)) {
                    throw new IOException("Downloaded content is not a valid PDF: " + entry.getKey());
                }

                // ダウンロード完了後だけ正式な保存先へ移動する。
                try {
                    Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException ignored) {
                    Files.move(temporary, target);
                }
                downloaded++;
                Thread.sleep(1_000);
            } finally {
                Files.deleteIfExists(temporary);
            }
        }

        System.out.printf("Complete. Downloaded: %d; skipped: %d; directory: %s%n",
                downloaded, skipped, outputDirectory);
    }

    /**
     * ファイル先頭がPDFヘッダーか検証する。
     *
     * @param path 検査対象のファイル
     * @return 正規ファイルかつ先頭が{@code %PDF-}の場合は{@code true}
     * @throws IOException ファイル情報または先頭5バイトの読み取りに失敗した場合
     */
    private static boolean isPdfFile(Path path) throws IOException {
        if (!Files.isRegularFile(path) || Files.size(path) < 5) {
            return false;
        }
        try (var channel = Files.newByteChannel(path);
                ReadableByteChannel readable = channel) {
            ByteBuffer header = ByteBuffer.allocate(5);
            while (header.hasRemaining() && readable.read(header) >= 0) {
                // ヘッダーの読み取り完了まで必要な分だけ読み込む。
            }
            header.flip();
            byte[] pdfHeader = "%PDF-".getBytes(StandardCharsets.US_ASCII);
            if (header.remaining() != pdfHeader.length) {
                return false;
            }
            for (int i = 0; i < pdfHeader.length; i++) {
                if (header.get() != pdfHeader[i]) {
                    return false;
                }
            }
            return true;
        }
    }

    /**
     * カレントディレクトリまたは配下のMavenプロジェクトから面積調ツールのプロジェクトディレクトリを検索する。
     *
     * @return 面積調ツールのディレクトリ。見つからない場合は正規化したカレントディレクトリ
     */
    private static Path findProjectDirectory() {
        Path current = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
        if (Files.isRegularFile(current.resolve("pom.xml"))
                && current.getFileName().toString().equalsIgnoreCase("menseki")) {
            return current;
        }
        Path nested = current.resolve("scripts").resolve("menseki");
        return Files.isRegularFile(nested.resolve("pom.xml")) ? nested : current;
    }
}
