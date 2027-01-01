package jp.co.demo.gsi.isj.service;

import java.io.IOException;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.Charset;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Service;

/**
 * 国土地理院の位置参照情報ページから、条件に合うZIP直リンクを生成する。
 */
@Service
public class IsjOfficialDownloadCatalog {
    /** 公式サイトで選択できる整備年度。 */
    public static final List<String> SURVEY_YEARS = List.of(
            "令和7年", "令和6年", "令和5年", "令和4年", "令和3年", "令和2年", "令和元年",
            "平成30年", "平成29年", "平成28年", "平成27年", "平成26年", "平成25年",
            "平成24年", "平成23年", "平成22年", "平成21年", "平成20年", "平成19年",
            "平成18年", "平成17年", "平成16年", "平成15年", "平成14年",
            "平成13年・平成12年");

    private static final URI OFFICIAL_BASE =
            URI.create("https://nlftp.mlit.go.jp/cgi-bin/isj/dls/");
    private static final Charset OFFICIAL_CHARSET = Charset.forName("EUC-JP");
    private static final Pattern DOWNLOAD_BUTTON = Pattern.compile(
            "DownLd_isj\\s*\\(\\s*'[^']*'\\s*,\\s*'([^']+\\.zip)'\\s*,\\s*'(/isj/dls/data/[^']+\\.zip)'");

    private final URI baseUri;

    /**
     * 公式ダウンロードページを取得するカタログを作る。
     */
    public IsjOfficialDownloadCatalog() {
        // 既定の国土地理院公式ダウンロードページを使う。
        this(OFFICIAL_BASE);
    }

    /**
     * 指定した公式ページを使うカタログを生成する（テスト用）。
     *
     * @param baseUri 公式サイトのダウンロードページURI
     */
    IsjOfficialDownloadCatalog(URI baseUri) {
        this.baseUri = baseUri;
    }

    /**
     * 年度、レベル、都道府県に一致するZIP直リンクを公式サイトから取得する。
     *
     * @param surveyYear 公式ページの整備年度
     * @param level gaikuまたはchoaza
     * @param prefectureCode 都道府県コード。空欄の場合は全国
     * @return ファイル名とZIP直リンクの一覧
     * @throws IOException 公式ページの取得または解析に失敗した場合
     * @throws InterruptedException 通信が中断された場合
     */
    public List<GeneratedZip> generateUrls(
            String surveyYear, String level, String prefectureCode)
            throws IOException, InterruptedException {
        validateSelection(surveyYear, level, prefectureCode);

        CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        HttpClient client = HttpClient.newBuilder()
                .cookieHandler(cookies)
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();

        request(client, "_choose_method.cgi", List.of());
        Document prefecturePage = Jsoup.parse(request(
                client, "_view_cities_wards.cgi",
                fields("sbm", "2", "action", "")));
        List<String> prefectureValues = prefectureValues(prefecturePage, prefectureCode);

        List<FormField> selectionFields = new ArrayList<>(fields(
                "sbm", "2",
                "srh", "",
                "oa", "",
                "pc", ""));
        prefectureValues.forEach(value -> selectionFields.add(new FormField("ac", value)));
        selectionFields.add(new FormField("cln", levelCode(level)));
        selectionFields.add(new FormField("cyn", surveyYear));

        Document filePage = Jsoup.parse(request(
                client, "_choose_files.cgi", selectionFields));
        List<FileSelection> files = fileSelections(filePage);
        if (files.isEmpty()) {
            return List.of();
        }

        List<FormField> confirmationFields = new ArrayList<>(selectionFields);
        files.forEach(file -> {
            confirmationFields.add(new FormField("chn", file.code()));
            confirmationFields.add(new FormField("data_kind", file.dataKind()));
        });
        Document confirmationPage = Jsoup.parse(request(
                client, "_view_stipulation.cgi", confirmationFields));

        List<FormField> downloadFields = hiddenFields(
                confirmationPage.selectFirst("form[action=_download_files.cgi]"));
        if (downloadFields.isEmpty()) {
            throw new IOException("公式サイトからダウンロード選択内容を取得できませんでした。");
        }
        Document downloadPage = Jsoup.parse(request(
                client, "_download_files.cgi", downloadFields));
        return directLinks(downloadPage);
    }

    /**
     * 入力条件が公式サイトの選択肢に含まれることを確認する。
     *
     * @param surveyYear 選択年度
     * @param level 選択レベル
     * @param prefectureCode 都道府県コード
     */
    private static void validateSelection(
            String surveyYear, String level, String prefectureCode) {
        if (!SURVEY_YEARS.contains(surveyYear)) {
            throw new IllegalArgumentException("選択できない整備年度です。");
        }
        if (!"gaiku".equals(level) && !"choaza".equals(level)) {
            throw new IllegalArgumentException("データレベルを選択してください。");
        }
        if (prefectureCode != null && !prefectureCode.isBlank()
                && !prefectureCode.matches("0[1-9]|[1-3][0-9]|4[0-7]")) {
            throw new IllegalArgumentException("都道府県コードは01～47で指定してください。");
        }
    }

    /**
     * 公式ページ上の都道府県チェック項目から、指定コードの選択値を得る。
     *
     * @param page 都道府県選択ページ
     * @param prefectureCode 選択する都道府県コード。空欄なら全都道府県
     * @return 公式サイトへ送信する都道府県値
     * @throws IOException 公式ページに必要な都道府県項目がない場合
     */
    private static List<String> prefectureValues(
            Document page, String prefectureCode) throws IOException {
        var inputs = page.select("input[type=checkbox][name=ac][id^=ac]");
        if (inputs.size() != 47) {
            throw new IOException("公式サイトから都道府県一覧を取得できませんでした。");
        }
        if (prefectureCode == null || prefectureCode.isBlank()) {
            return inputs.eachAttr("value");
        }
        String inputId = "ac" + prefectureCode;
        Element selected = page.selectFirst("input[type=checkbox][name=ac]#" + inputId);
        if (selected == null) {
            throw new IOException("公式サイトに指定した都道府県がありません。");
        }
        return List.of(selected.attr("value"));
    }

    /**
     * 表示されたファイル行から、確認画面に渡すファイル識別子を読む。
     *
     * @param page ZIPファイル一覧ページ
     * @return 選択可能なファイルの識別子
     */
    private static List<FileSelection> fileSelections(Document page) {
        List<FileSelection> files = new ArrayList<>();
        for (Element row : page.select("tr")) {
            Element checkbox = row.selectFirst("input[type=checkbox][name=chn]");
            Element dataKind = row.selectFirst("input[type=hidden][name=data_kind]");
            if (checkbox != null && dataKind != null) {
                files.add(new FileSelection(
                        checkbox.attr("value"), dataKind.attr("value")));
            }
        }
        return files;
    }

    /**
     * 確認フォームのhidden値を名前と値の組で取り出す。
     *
     * @param form 公式サイトのダウンロード確認フォーム
     * @return POST時に引き継ぐhidden項目
     */
    private static List<FormField> hiddenFields(Element form) {
        if (form == null) {
            return List.of();
        }
        return form.select("input[type=hidden][name]").stream()
                .map(input -> new FormField(input.attr("name"), input.attr("value")))
                .toList();
    }

    /**
     * ダウンロードボタンのJavaScriptからZIP名と直リンクを取り出す。
     *
     * @param page ZIPのダウンロードボタンがあるページ
     * @return ファイル名と絶対URLの一覧
     * @throws IOException リンクを一件も解析できない場合
     */
    private List<GeneratedZip> directLinks(Document page) throws IOException {
        List<GeneratedZip> links = new ArrayList<>();
        page.select("input[onclick]").forEach(input -> {
            Matcher matcher = DOWNLOAD_BUTTON.matcher(input.attr("onclick"));
            if (matcher.find()) {
                links.add(new GeneratedZip(
                        matcher.group(1),
                        URI.create("https://nlftp.mlit.go.jp" + matcher.group(2)).toString()));
            }
        });
        if (links.isEmpty()) {
            String message = page.text().contains("該当するファイルはありません")
                    ? "選択条件に一致するZIPファイルはありません。"
                    : "公式サイトのZIPダウンロードURLを解析できませんでした。";
            throw new IOException(message);
        }
        return List.copyOf(links);
    }

    /**
     * 公式サイトへGETまたはEUC-JP形式のフォームPOSTを行い、HTMLを返す。
     *
     * @param client Cookieを保持したHTTPクライアント
     * @param path 公式サイト内のCGIパス
     * @param fields POSTする項目。空ならGET
     * @return EUC-JPでデコードしたHTML
     * @throws IOException 通信に失敗した場合やHTTP応答が正常でない場合
     * @throws InterruptedException 通信が中断された場合
     */
    private String request(
            HttpClient client, String path, List<FormField> fields)
            throws IOException, InterruptedException {
        URI uri = baseUri.resolve(path);
        HttpRequest.Builder request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(30))
                .header("User-Agent", "gsi-area/1.0");
        if (fields.isEmpty()) {
            request.GET();
        } else {
            request.header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(
                            encodeForm(fields), java.nio.charset.StandardCharsets.US_ASCII));
        }
        HttpResponse<byte[]> response = client.send(
                request.build(), HttpResponse.BodyHandlers.ofByteArray());
        if (response.statusCode() < 200 || response.statusCode() >= 300
                || !"nlftp.mlit.go.jp".equalsIgnoreCase(response.uri().getHost())
                        && !"localhost".equalsIgnoreCase(response.uri().getHost())) {
            throw new IOException("公式ダウンロードページの応答が正常ではありません。");
        }
        return new String(response.body(), OFFICIAL_CHARSET);
    }

    /**
     * フォーム項目をEUC-JP準拠のapplication/x-www-form-urlencoded文字列にする。
     *
     * @param fields 送信する項目
     * @return URLエンコード済みのフォーム本文
     */
    private static String encodeForm(List<FormField> fields) {
        return fields.stream()
                .map(field -> URLEncoder.encode(field.name(), OFFICIAL_CHARSET) + "="
                        + URLEncoder.encode(field.value(), OFFICIAL_CHARSET))
                .collect(Collectors.joining("&"));
    }

    /**
     * 位置参照情報のレベルを公式サイトの選択コードに変換する。
     *
     * @param level gaikuまたはchoaza
     * @return 公式サイトのレベルコード
     */
    private static String levelCode(String level) {
        return "gaiku".equals(level) ? "10" : "01";
    }

    /**
     * フォーム項目を名前と値のペアにする。
     *
     * @param namesAndValues 名前と値を交互に並べた文字列
     * @return フォーム項目
     */
    private static List<FormField> fields(String... namesAndValues) {
        List<FormField> fields = new ArrayList<>();
        for (int index = 0; index < namesAndValues.length; index += 2) {
            fields.add(new FormField(namesAndValues[index], namesAndValues[index + 1]));
        }
        return fields;
    }

    /**
     * 公式サイトへ送信するフォーム項目の名前と値。
     *
     * @param name フォーム項目名
     * @param value フォーム項目値
     */
    private record FormField(String name, String value) {
    }

    /**
     * 公式サイトのファイル選択フォームで使う識別子。
     *
     * @param code ファイル選択コード
     * @param dataKind ファイル種別コード
     */
    private record FileSelection(String code, String dataKind) {
    }

    /**
     * 公式サイトで選択したZIPファイルの名前と直接取得できるURL。
     *
     * @param fileName ZIPファイル名
     * @param url HTTPSのZIP直リンク
     */
    public record GeneratedZip(String fileName, String url) {
    }
}

