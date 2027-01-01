package jp.co.demo.evidence;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.List;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFRow;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * ブラウザーテストを開始する前に、テスト観点と期待結果をExcelへ出力する。
 */
public class CreateLoadingDialogTestSpecification {
    /** evidence.rootで上書きできる、このテスト一式の保存先。 */
    private static final Path PROJECT_ROOT = Paths.get(System.getProperty(
            "evidence.root",
            "C:/git/gsi-area/test/all-screens"));

    /** 仕様書に記載する列の見出し。 */
    private static final List<String> HEADERS = List.of(
            "テストID", "分類", "テスト対象", "事前条件",
            "テスト手順", "期待結果", "実行結果", "状態");

    /** JUnitテストに対応した、実行前のテスト仕様。 */
    private static final List<List<String>> TEST_CASES = List.of(
            testCase("EVD-01", "エビデンス生成", "CreateLoadingDialogEvidence",
                    "Surefireレポートが存在しない",
                    "生成プログラムを実行し、出力ブックをプログラムから読み込んで内容を確認する",
                    "ブックが作成され、Test RunにPENDINGと「No JUnit test run found」が記録される"),
            testCase("XML-01", "XML読込", "SurefireTestResultReader",
                    "PASS、SKIP、FAILを含むSurefire形式XMLがある",
                    "XMLレポートを読み込む",
                    "各testcaseがPASS、SKIP、FAILに分類され、suite名・テスト名・失敗メモが保持される"),
            testCase("XML-02", "XML読込", "SurefireTestResultReader",
                    "レポートフォルダーが存在しない",
                    "結果読込を実行する",
                    "PENDINGの「No JUnit test run found」が1件返る"),
            testCase("XML-03", "XML読込", "SurefireTestResultReader",
                    "Surefire形式でないXMLだけが置かれている",
                    "結果読込を実行する",
                    "対象外ファイルを解析せず、PENDINGの「No test cases found」が返る"),
            testCase("XML-04", "XML読込", "SurefireTestResultReader",
                    "DOCTYPEと外部実体を含むSurefire形式XMLがある",
                    "XMLレポートを読み込む",
                    "危険なDOCTYPEを含むXMLとして解析が拒否される"),
            testCase("XLS-01", "Excel出力", "EvidenceWorkbookWriter",
                    "テスト結果1件と、長い同一接頭辞を持つPNG画像2枚がある",
                    "Excelブックを生成し、シート・結果行・埋め込み画像を確認する",
                    "HierarchyとTest Run、画像別のシート2枚が作成され、結果と画像2枚が記録される"),
            testCase("DATA-01", "結果データ", "TestResult",
                    "状態名がPASS、FAIL、SKIP、PENDINGのいずれか",
                    "各状態で結果データを生成する",
                    "4種類すべての状態が受け付けられる"),
            testCase("DATA-02", "結果データ", "TestResult",
                    "状態名が定義外のUNKNOWN",
                    "結果データを生成する",
                    "IllegalArgumentExceptionが発生し、不正な状態を受け付けない"),
            testCase("UI-01", "ブラウザー統合", "NavigationLoadingDialogTest",
                    "8080番でアプリが稼働し、Edgeを画面表示で起動できる",
                    "面積SQL画面を開き、可視カーソルでホームリンクをクリックする。遷移開始後、500ms前後と完了後に状態を確認する",
                    "初期表示と500ms未満では閉じ、遷移中は表示し、遷移完了後は閉じる。通常・表示中・遷移後のキャプチャが保存される"));

    /**
     * 仕様書をExcelファイルとして生成する。
     *
     * @param args コマンドライン引数（現在は使用しない）
     * @throws IOException 保存先またはExcelファイルを扱えない場合
     */
    public static void main(String[] args) throws IOException {
        Path output = PROJECT_ROOT.resolve("results/loading-dialog-test-specification-"
                + LocalDate.now() + ".xlsx");
        writeSpecification(output);
        System.out.println(output);
    }

    /**
     * テストケース一覧を読みやすい書式でExcelに保存する。
     *
     * @param output 作成する仕様書のパス
     * @throws IOException 保存先またはExcelファイルを扱えない場合
     */
    static void writeSpecification(Path output) throws IOException {
        Files.createDirectories(output.getParent());
        /**
         * リソースを確保し、処理後に解放する。
         */
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            XSSFSheet sheet = workbook.createSheet("テスト仕様書");
            sheet.createFreezePane(0, 1);
            XSSFCellStyle headerStyle = createHeaderStyle(workbook);
            XSSFCellStyle bodyStyle = createBodyStyle(workbook);

            /**
             * 出力データを書き込む。
             */
            writeRow(sheet.createRow(0), HEADERS, headerStyle);
            int rowNumber = 1;
            for (List<String> testCase : TEST_CASES) {
                XSSFRow row = sheet.createRow(rowNumber++);
                /**
                 * 出力データを書き込む。
                 */
                writeRow(row, testCase, bodyStyle);
                row.setHeightInPoints(72);
            }

            int[] widths = { 12, 20, 32, 42, 60, 68, 32, 14 };
            for (int column = 0; column < widths.length; column++) {
                sheet.setColumnWidth(column, widths[column] * 256);
            }
            /**
             * リソースを確保し、処理後に解放する。
             */
            try (var stream = Files.newOutputStream(output)) {
                workbook.write(stream);
            }
        }
    }

    /**
     * テストケースの仕様と、実行前であることを表す初期状態を作る。
     *
     * @param id           一意なテストID
     * @param category     テストの分類
     * @param target       テスト対象クラス
     * @param precondition 実行前に必要な条件
     * @param steps        実行する操作
     * @param expected     期待する結果
     * @return 仕様書の1行分の列データ
     */
    private static List<String> testCase(
            String id,
            String category,
            String target,
            String precondition,
            String steps,
            String expected) {
        return List.of(id, category, target, precondition, steps, expected, "", "未実施");
    }

    /**
     * 見出し用の背景色、文字色、罫線を設定する。
     *
     * @param workbook 書式を追加するブック
     * @return 見出し用セル書式
     */
    private static XSSFCellStyle createHeaderStyle(XSSFWorkbook workbook) {
        XSSFCellStyle style = workbook.createCellStyle();
        style.setFillForegroundColor(IndexedColors.DARK_GREEN.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setAlignment(HorizontalAlignment.CENTER);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setWrapText(true);
        setBorders(style);
        var font = workbook.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        style.setFont(font);
        return style;
    }

    /**
     * 本文用に折り返しと上寄せ、罫線を設定する。
     *
     * @param workbook 書式を追加するブック
     * @return 本文用セル書式
     */
    private static XSSFCellStyle createBodyStyle(XSSFWorkbook workbook) {
        XSSFCellStyle style = workbook.createCellStyle();
        style.setVerticalAlignment(VerticalAlignment.TOP);
        style.setWrapText(true);
        setBorders(style);
        return style;
    }

    /**
     * セルの四辺に細い罫線を設定する。
     *
     * @param style 罫線を設定するセル書式
     */
    private static void setBorders(XSSFCellStyle style) {
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
    }

    /**
     * 文字列を1行分のセルへ書き込み、指定の書式を適用する。
     *
     * @param row    書き込み先の行
     * @param values セルに設定する文字列
     * @param style  行に適用するセル書式
     */
    private static void writeRow(XSSFRow row, List<String> values, XSSFCellStyle style) {
        for (int column = 0; column < values.size(); column++) {
            var cell = row.createCell(column);
            cell.setCellValue(values.get(column));
            cell.setCellStyle(style);
        }
    }
}
