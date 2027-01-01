package jp.co.demo.evidence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * エビデンス生成の起動クラスがレポート不在時もブックを作ることを確認する。
 */
class CreateLoadingDialogEvidenceTest {
    /** テストごとにJUnitが用意する一時フォルダー。 */
    @TempDir
    Path tempDirectory;

    /**
     * ブラウザーテスト結果がない場合、PENDINGを記載したブックを作成する。
     *
     * @throws Exception Excelファイルの生成や読込に失敗した場合
     */
    @Test
    void createsPendingEvidenceWhenNoBrowserTestReportExists() throws Exception {
        // 事前準備
        // 実行
        String previousRoot = System.getProperty("evidence.root");
        System.setProperty("evidence.root", tempDirectory.toString());
        try {
            CreateLoadingDialogEvidence.main(new String[0]);
        } finally {
            if (previousRoot == null) {
                System.clearProperty("evidence.root");
            } else {
                System.setProperty("evidence.root", previousRoot);
            }
        }

        Path workbookPath = tempDirectory.resolve("results/loading-dialog-evidence-"
                + LocalDate.now() + ".xlsx");
        
        // 検証
        assertTrue(Files.isRegularFile(workbookPath));
        
        try (XSSFWorkbook workbook = new XSSFWorkbook(Files.newInputStream(workbookPath))) {
            // 検証
            assertEquals("PENDING", workbook.getSheet("Test Run").getRow(3)
                    .getCell(3).getStringCellValue());
            // 検証
            assertEquals("No JUnit test run found",
                    workbook.getSheet("Test Run").getRow(3)
                            .getCell(1).getStringCellValue());
        }
    }
}

