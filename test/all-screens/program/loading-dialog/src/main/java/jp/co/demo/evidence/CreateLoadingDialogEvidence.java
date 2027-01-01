package jp.co.demo.evidence;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;

/**
 * ブラウザーテストの実行結果と画面キャプチャから、Excelエビデンスを作成する起動クラス。
 */
public class CreateLoadingDialogEvidence {
        /** evidence.rootで上書きできる、このエビデンス一式の保存先。 */
        private static final Path PROJECT_ROOT = Paths.get(System.getProperty(
                        "evidence.root",
                        "C:/git/gsi-area/test/all-screens"));

        /**
         * Surefireの結果とキャプチャを読み込み、Excelファイルへ出力する。
         *
         * @param args コマンドライン引数（現在は使用しない）
         * @throws Exception 結果読込またはExcel出力に失敗した場合
         */
        public static void main(String[] args) throws Exception {
                Path reportsDirectory = PROJECT_ROOT.resolve(
                                "program/loading-dialog/target/surefire-reports");
                Path capturesDirectory = PROJECT_ROOT.resolve("captures");
                Path output = PROJECT_ROOT.resolve("results/loading-dialog-evidence-"
                                + LocalDate.now() + ".xlsx");

                Files.createDirectories(capturesDirectory);
                var testResults = new SurefireTestResultReader(reportsDirectory).read();
                new EvidenceWorkbookWriter(capturesDirectory).write(testResults, output);

                System.out.println(output);
        }
}
