package jp.co.demo.evidence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 事前テスト仕様書に必要なケースと実行前状態が記録されることを確認する。
 */
class CreateLoadingDialogTestSpecificationTest {
    /** テスト用の仕様書を保存する一時フォルダー。 */
    @TempDir
    Path tempDirectory;

    /**
     * 仕様書が全テストケースを含み、実行結果欄を未実施で初期化する。
     *
     * @throws Exception Excelファイルの作成または読込に失敗した場合
     */
    @Test
    void writesTestCasesWithNotRunStatus() throws Exception {
        // 事前準備
        // 実行
        Path output = tempDirectory.resolve("specification.xlsx");

        CreateLoadingDialogTestSpecification.writeSpecification(output);

        
        // 検証
        assertTrue(Files.isRegularFile(output));
        
        try (XSSFWorkbook workbook = new XSSFWorkbook(Files.newInputStream(output))) {
            var sheet = workbook.getSheet("テスト仕様書");
            // 検証
            assertEquals("テストID", sheet.getRow(0).getCell(0).getStringCellValue());
            // 検証
            assertEquals("UI-01", sheet.getRow(9).getCell(0).getStringCellValue());
            // 検証
            assertEquals("未実施", sheet.getRow(9).getCell(7).getStringCellValue());
            // 検証
            assertEquals(10, sheet.getLastRowNum() + 1);
        }
    }
}

