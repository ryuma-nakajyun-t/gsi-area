package jp.co.demo.evidence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.xml.sax.SAXException;

/**
 * Surefire XML読取クラスの正常系、未実行時、XML拒否動作を確認する。
 */
class SurefireTestResultReaderTest {
    /** テスト用レポートを置く一時フォルダー。 */
    @TempDir
    Path tempDirectory;

    /**
     * 成功、スキップ、失敗の各XML要素を対応する状態に変換する。
     *
     * @throws Exception テスト用XMLの作成または読取に失敗した場合
     */
    @Test
    void readsPassSkipAndFailureResults() throws Exception {
        // 事前準備
        // 実行
        Path report = Files.createDirectory(tempDirectory.resolve("reports"));
        Files.writeString(report.resolve("TEST-BrowserSuite.xml"), """
                <testsuite name="BrowserSuite">
                  <testcase name="passes" time="0.1"/>
                  <testcase name="skips" time="0.2"><skipped/></testcase>
                  <testcase name="fails" time="0.3"><failure/></testcase>
                </testsuite>
                """);

        List<TestResult> results = new SurefireTestResultReader(report).read();

        // 検証
        assertEquals(List.of("PASS", "SKIP", "FAIL"),
                results.stream().map(TestResult::status).toList());
        // 検証
        assertEquals("BrowserSuite", results.get(0).suite());
        // 検証
        assertEquals("fails", results.get(2).test());
        // 検証
        assertEquals("Check Surefire XML for stack trace", results.get(2).notes());
    }

    /**
     * レポートフォルダーが存在しない場合は未実行結果を返す。
     *
     * @throws Exception ファイルシステムの確認に失敗した場合
     */
    @Test
    void returnsPendingWhenReportDirectoryIsMissing() throws Exception {
        // 事前準備
        List<TestResult> results = new SurefireTestResultReader(
                tempDirectory.resolve("missing")).read();

        // 検証
        assertEquals(1, results.size());
        // 検証
        assertEquals("PENDING", results.get(0).status());
        // 検証
        assertEquals("No JUnit test run found", results.get(0).test());
    }

    /**
     * Surefire形式以外のファイルを無視し、テストなしの結果を返す。
     *
     * @throws Exception テスト用ファイルの作成または読取に失敗した場合
     */
    @Test
    void ignoresNonSurefireFilesAndReturnsPendingWhenNoCasesExist() throws Exception {
        // 事前準備
        // 実行
        Path report = Files.createDirectory(tempDirectory.resolve("reports"));
        Files.writeString(report.resolve("ignored.xml"), "not XML");

        List<TestResult> results = new SurefireTestResultReader(report).read();

        // 検証
        assertEquals(1, results.size());
        // 検証
        assertEquals("PENDING", results.get(0).status());
        // 検証
        assertEquals("No test cases found", results.get(0).test());
    }

    /**
     * 外部実体を含むDOCTYPE宣言のあるXMLを拒否する。
     *
     * @throws Exception テスト用XMLの作成に失敗した場合
     */
    @Test
    void rejectsReportsContainingDoctypeDeclarations() throws Exception {
        // 事前準備
        // 実行
        Path report = Files.createDirectory(tempDirectory.resolve("reports"));
        Files.writeString(report.resolve("TEST-Malicious.xml"), """
                <!DOCTYPE testsuite [<!ENTITY xxe SYSTEM "file:///test-secret">]>
                <testsuite name="Malicious">
                  <testcase name="&xxe;" time="0"/>
                </testsuite>
                """);

        // 検証
        assertThrows(SAXException.class,
                () -> new SurefireTestResultReader(report).read());
    }
}

