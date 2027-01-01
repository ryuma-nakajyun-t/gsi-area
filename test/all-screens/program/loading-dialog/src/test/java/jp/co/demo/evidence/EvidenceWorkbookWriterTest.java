package jp.co.demo.evidence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

import javax.imageio.ImageIO;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Excel出力クラスが結果一覧と複数のキャプチャを正しくブック化することを確認する。
 */
class EvidenceWorkbookWriterTest {
    /** テスト用画像と生成ブックを置く一時フォルダー。 */
    @TempDir
    Path tempDirectory;

    /**
     * テスト結果を記録し、長い画像名でも別々の画像シートを作成する。
     *
     * @throws Exception 画像またはExcelファイルの作成・読込に失敗した場合
     */
    @Test
    void writesTestRowsAndSeparateSheetsForEachCapture() throws Exception {
        // 事前準備
        // 実行
        Path captures = Files.createDirectory(tempDirectory.resolve("captures"));
        String repeatedPrefix = "capture_" + "x".repeat(32);
        writePng(captures.resolve(repeatedPrefix + "a.png"));
        writePng(captures.resolve(repeatedPrefix + "b.png"));
        Path output = tempDirectory.resolve("results/evidence.xlsx");
        TestResult test = new TestResult(
                "Browser", "showsDialog", "0.5 s", "PASS",
                LocalDateTime.now().toString(), "http://localhost:8080",
                "06-browser-loading-dialog.png", "");

        
        new EvidenceWorkbookWriter(captures).write(List.of(test), output);

        
        // 検証
        assertTrue(Files.isRegularFile(output));
        
        try (XSSFWorkbook workbook = new XSSFWorkbook(Files.newInputStream(output))) {
            // 検証
            assertEquals(4, workbook.getNumberOfSheets());
            // 検証
            assertEquals("Browser", workbook.getSheet("Test Run").getRow(3)
                    .getCell(0).getStringCellValue());
            // 検証
            assertEquals("PASS", workbook.getSheet("Test Run").getRow(3)
                    .getCell(3).getStringCellValue());
            // 検証
            assertEquals(2, workbook.getAllPictures().size());

            String firstCaptureSheet = workbook.getSheetName(2);
            String secondCaptureSheet = workbook.getSheetName(3);
            // 検証
            assertNotEquals(firstCaptureSheet, secondCaptureSheet);
            // 検証
            assertTrue(firstCaptureSheet.length() <= 31);
            // 検証
            assertTrue(secondCaptureSheet.length() <= 31);
        }
    }

    /**
     * 内容を識別できる小さなPNG画像をテスト用に作成する。
     *
     * @param path 作成する画像ファイルのパス
     * @throws Exception 画像を書き込めない場合
     */
    private static void writePng(Path path) throws Exception {
        BufferedImage image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, 0x336699);
        ImageIO.write(image, "png", path.toFile());
    }
}

