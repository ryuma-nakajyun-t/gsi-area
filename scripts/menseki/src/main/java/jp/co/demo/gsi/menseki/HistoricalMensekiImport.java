package jp.co.demo.gsi.menseki;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;

/**
 * 過去面積調本編PDFからOCR・抽出・TSV・SQL生成までの一連処理を実行する。
 */
public final class HistoricalMensekiImport {

    /**
     * インスタンス生成を許可しないユーティリティコンストラクター。
     */
    private HistoricalMensekiImport() {
    }

    /**
     * テキストを抽出できないスキャンPDFへOCRを適用し、面積調レコードを抽出してSQLへ変換する。
     *
     * @param args PDFディレクトリ、出力SQLパス、OCR解像度の順に指定する任意引数
     * @throws Exception PDFディレクトリの不在、OCR、抽出、TSV作成、SQL生成に失敗した場合
     */
    public static void main(String[] args) throws Exception {
        // 引数は「PDFディレクトリ」「出力SQL」「OCR解像度」を受け取る。
        Path projectDirectory = findProjectDirectory();
        Path repositoryDirectory = projectDirectory.getParent().getParent();
        Path pdfDirectory = args.length > 0
                ? Path.of(args[0]).toAbsolutePath().normalize()
                : projectDirectory.resolve("data").resolve("menseki-pdf");
        Path sqlOutput = args.length > 1
                ? Path.of(args[1]).toAbsolutePath().normalize()
                : repositoryDirectory.resolve("springboot-area").resolve("database")
                        .resolve("03_import_historical_area.sql");
        int dpi = args.length > 2 ? Integer.parseInt(args[2]) : 300;

        if (!Files.isDirectory(pdfDirectory)) {
            throw new IOException("PDF directory not found: " + pdfDirectory);
        }

        List<Path> pdfFiles;
        try (var paths = Files.list(pdfDirectory)) {
            pdfFiles = paths
                    .filter(path -> path.getFileName().toString()
                            .matches("GSI-menseki\\d{8}\\.pdf"))
                    .sorted()
                    .toList();
        }
        if (pdfFiles.isEmpty()) {
            throw new IOException("No main survey PDFs found in " + pdfDirectory);
        }

        Files.createDirectories(projectDirectory.resolve("target").resolve("ocr"));
        Path ocrDirectory = projectDirectory.resolve("target").resolve("ocr");
        Path tsvPath = projectDirectory.resolve("target").resolve("all-surveys.tsv");

        int scannedCount = 0;
        for (Path pdf : pdfFiles) {
            int characters;
            try (PDDocument document = Loader.loadPDF(pdf.toFile())) {
                PDFTextStripper stripper = new PDFTextStripper();
                stripper.setSortByPosition(true);
                characters = stripper.getText(document).length();
            }

            // テキストが十分に抽出できない調査票だけWindows OCRへ委譲する。
            if (characters < 10_000) {
                Path ocrText = ocrDirectory.resolve(
                        pdf.getFileName().toString().replaceAll("\\.pdf$", ".txt"));
                OcrScannedPdf.main(new String[] {
                        pdf.toString(),
                        ocrText.toString(),
                        String.valueOf(dpi)
                });
                scannedCount++;
            }
        }

        Files.createDirectories(tsvPath.getParent());
        PdfSurveyExtractor.main(new String[] {
                pdfDirectory.toString(),
                tsvPath.toString(),
                ocrDirectory.toString()
        });

        Files.createDirectories(sqlOutput.getParent());
        HistoricalAreaSqlGenerator.main(new String[] {
                tsvPath.toString(),
                sqlOutput.toString()
        });

        System.out.printf("Processed %d main PDFs; OCR applied to %d.%n",
                pdfFiles.size(), scannedCount);
        System.out.println("Import SQL: " + sqlOutput);
    }

    /**
     * カレントディレクトリまたは配下のMavenプロジェクトから面積調ツールのディレクトリを特定する。
     *
     * @return 面積調ツールのプロジェクトディレクトリ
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
