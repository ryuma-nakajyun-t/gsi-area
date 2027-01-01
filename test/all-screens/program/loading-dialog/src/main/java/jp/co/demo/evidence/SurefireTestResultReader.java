package jp.co.demo.evidence;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Maven Surefireが出力したXMLレポートを、エビデンス用のテスト結果に変換する。
 */
final class SurefireTestResultReader {
    /** レポートに記録する実行時刻の書式。ミリ秒は常に3桁。 */
    private static final DateTimeFormatter TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS");

    /** Surefire XMLレポートを探すフォルダー。 */
    private final Path reportsDirectory;

    /**
     * 読み込み対象のレポートフォルダーを指定する。
     *
     * @param reportsDirectory Surefire XMLレポートの保存先
     */
    SurefireTestResultReader(Path reportsDirectory) {
        this.reportsDirectory = reportsDirectory;
    }

    /**
     * レポートをファイル名順に読み、各テストケースの結果を返す。
     *
     * @return 読み取った結果。レポートやテストケースがない場合はPENDINGを返す
     * @throws Exception XMLの解析やファイルの読み込みに失敗した場合
     */
    List<TestResult> read() throws Exception {
        if (!Files.isDirectory(reportsDirectory)) {
            return List.of(pendingResult("No JUnit test run found"));
        }

        List<TestResult> results = new ArrayList<>();
        /**
         * リソースを確保し、処理後に解放する。
         */
        try (var reports = Files.list(reportsDirectory)) {
            for (Path report : reports
                    .filter(SurefireTestResultReader::isSurefireReport)
                    .sorted()
                    .toList()) {
                /**
                 * 入力データを読み込む。
                 */
                readReport(report, results);
            }
        }

        if (results.isEmpty()) {
            results.add(pendingResult("No test cases found"));
        }
        return List.copyOf(results);
    }

    /**
     * 1つのXMLからテストケースを読み取り、結果リストへ追加する。
     *
     * @param report  読み込むXMLファイル
     * @param results 読み取った結果を追加するリスト
     * @throws Exception XMLの解析やファイルの読み込みに失敗した場合
     */
    private void readReport(Path report, List<TestResult> results) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature(
                "http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature(
                "http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature(
                "http://xml.org/sax/features/external-parameter-entities", false);

        Element suite = factory.newDocumentBuilder()
                .parse(report.toFile())
                .getDocumentElement();
        NodeList testCases = suite.getElementsByTagName("testcase");
        for (int i = 0; i < testCases.getLength(); i++) {
            Element testCase = (Element) testCases.item(i);
            String name = testCase.getAttribute("name");
            String status = statusOf(testCase);
            results.add(new TestResult(
                    suite.getAttribute("name"),
                    name,
                    testCase.getAttribute("time") + " s",
                    status,
                    now(),
                    "http://localhost:8080",
                    name.contains("showsDialog")
                            ? LocalDate.now() + "-06-browser-loading-dialog.png"
                            : "",
                    "FAIL".equals(status)
                            ? "Check Surefire XML for stack trace"
                            : ""));
        }
    }

    /**
     * ファイル名がSurefireレポートの形式か判定する。
     *
     * @param path 判定対象のファイル
     * @return TEST-で始まり.xmlで終わる場合はtrue
     */
    private static boolean isSurefireReport(Path path) {
        String filename = path.getFileName().toString();
        return filename.startsWith("TEST-") && filename.endsWith(".xml");
    }

    /**
     * XML内のfailure、error、skipped要素からテスト結果を決める。
     *
     * @param testCase 判定対象のtestcase要素
     * @return FAIL、SKIP、またはPASS
     */
    private static String statusOf(Element testCase) {
        if (testCase.getElementsByTagName("failure").getLength() > 0
                || testCase.getElementsByTagName("error").getLength() > 0) {
            return "FAIL";
        }
        if (testCase.getElementsByTagName("skipped").getLength() > 0) {
            return "SKIP";
        }
        return "PASS";
    }

    /**
     * テスト結果を読み取れない場合に、理由を添えたPENDING結果を作る。
     *
     * @param name 状況を説明するテスト名
     * @return 未実行状態を表す結果
     */
    private static TestResult pendingResult(String name) {
        return new TestResult(
                "Browser",
                name,
                "-",
                "PENDING",
                now(),
                "http://localhost:8080",
                "",
                "Run run-browser-test.ps1 first");
    }

    /**
     * 現在時刻をエビデンス記録用の文字列にする。
     *
     * @return ISO形式のローカル日時
     */
    private static String now() {
        return LocalDateTime.now().format(TIMESTAMP_FORMAT);
    }
}
