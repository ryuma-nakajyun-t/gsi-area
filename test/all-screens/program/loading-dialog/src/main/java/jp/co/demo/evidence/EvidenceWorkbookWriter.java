package jp.co.demo.evidence;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCell;
import org.apache.poi.xssf.usermodel.XSSFDrawing;
import org.apache.poi.xssf.usermodel.XSSFPicture;
import org.apache.poi.xssf.usermodel.XSSFClientAnchor;
import org.apache.poi.xssf.usermodel.XSSFRow;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * テスト結果とPNGキャプチャを、一覧および画像シートを持つExcelブックにまとめる。
 */
final class EvidenceWorkbookWriter {
    /** Excelに画像として貼り付けるキャプチャの保存先。 */
    private final Path capturesDirectory;

    /**
     * キャプチャを読み込むフォルダーを指定する。
     *
     * @param capturesDirectory PNG画像が保存されているフォルダー
     */
    EvidenceWorkbookWriter(Path capturesDirectory) {
        this.capturesDirectory = capturesDirectory;
    }

    /**
     * 結果一覧とキャプチャをブックにまとめ、指定先へ保存する。
     *
     * @param tests  Excelへ記載するテスト結果
     * @param output 作成するExcelファイルのパス
     * @throws IOException フォルダー、画像、またはExcelファイルを扱えない場合
     */
    void write(List<TestResult> tests, Path output) throws IOException {
        Files.createDirectories(output.getParent());
        /**
         * リソースを確保し、処理後に解放する。
         */
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            /**
             * 対象データを生成する。
             */
            createHierarchySheet(workbook, tests);
            /**
             * 対象データを生成する。
             */
            createTestRunSheet(workbook, tests);
            /**
             * 対象データを生成する。
             */
            createCaptureSheets(workbook);

            /**
             * リソースを確保し、処理後に解放する。
             */
            try (var stream = Files.newOutputStream(output)) {
                workbook.write(stream);
            }
        }
    }

    /**
     * テストとキャプチャのファイル一覧をHierarchyシートに作成する。
     *
     * @param workbook 書き込み先のExcelブック
     * @param tests    一覧へ記載するテスト結果
     * @throws IOException キャプチャフォルダーを読み込めない場合
     */
    private void createHierarchySheet(
            XSSFWorkbook workbook, List<TestResult> tests) throws IOException {
        XSSFSheet sheet = workbook.createSheet("Hierarchy");
        sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 2));
        XSSFRow title = sheet.createRow(0);
        XSSFCell titleCell = title.createCell(0);
        titleCell.setCellValue("Browser Test Hierarchy");
        titleCell.setCellStyle(headerStyle(workbook));

        XSSFRow header = sheet.createRow(2);
        /**
         * 指定された値を設定する。
         */
        setValues(header, List.of("Suite", "Test", "Artifact"));
        /**
         * 指定処理を実行する。
         */
        styleHeaderRow(workbook, header);

        List<List<String>> entries = new ArrayList<>();
        for (TestResult test : tests) {
            entries.add(List.of(
                    test.suite(),
                    test.test(),
                    test.capture().isBlank() ? "No screenshot" : test.capture()));
        }
        /**
         * リソースを確保し、処理後に解放する。
         */
        try (var files = Files.list(capturesDirectory)) {
            files.filter(EvidenceWorkbookWriter::isPng)
                    .sorted()
                    .forEach(path -> entries.add(List.of(
                            "Capture",
                            path.getFileName().toString(),
                            "captures/" + path.getFileName())));
        }

        int rowNumber = 3;
        for (List<String> values : entries) {
            setValues(sheet.createRow(rowNumber++), values);
        }
        sheet.setColumnWidth(0, 16 * 256);
        sheet.setColumnWidth(1, 34 * 256);
        sheet.setColumnWidth(2, 68 * 256);
    }

    /**
     * 実行日時や合否など、テスト結果の詳細をTest Runシートに作成する。
     *
     * @param workbook 書き込み先のExcelブック
     * @param tests    記載するテスト結果
     */
    private void createTestRunSheet(
            XSSFWorkbook workbook, List<TestResult> tests) {
        XSSFSheet sheet = workbook.createSheet("Test Run");
        sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 7));
        XSSFRow title = sheet.createRow(0);
        XSSFCell titleCell = title.createCell(0);
        titleCell.setCellValue("500ms Loading Dialog - Browser Test");
        titleCell.setCellStyle(headerStyle(workbook));

        XSSFRow header = sheet.createRow(2);
        /**
         * 指定された値を設定する。
         */
        setValues(header, List.of(
                "Suite", "Test", "Duration", "Status", "Executed",
                "URL", "Capture", "Notes"));
        /**
         * 指定処理を実行する。
         */
        styleHeaderRow(workbook, header);

        int rowNumber = 3;
        for (TestResult test : tests) {
            XSSFRow row = sheet.createRow(rowNumber++);
            /**
             * 指定された値を設定する。
             */
            setValues(row, List.of(
                    test.suite(), test.test(), test.duration(), test.status(),
                    test.executed(), test.url(), test.capture(), test.notes()));
            row.getCell(3).setCellStyle(statusStyle(workbook, test.status()));
        }

        int[] widths = { 16, 34, 12, 12, 26, 34, 68, 42 };
        for (int i = 0; i < widths.length; i++) {
            sheet.setColumnWidth(i, widths[i] * 256);
        }
    }

    /**
     * キャプチャフォルダー内のPNGごとに画像シートを作成する。
     *
     * @param workbook 画像シートを追加するExcelブック
     * @throws IOException キャプチャフォルダーを読み込めない場合
     */
    private void createCaptureSheets(XSSFWorkbook workbook) throws IOException {
        /**
         * リソースを確保し、処理後に解放する。
         */
        try (var files = Files.list(capturesDirectory)) {
            List<Path> images = files
                    .filter(EvidenceWorkbookWriter::isPng)
                    .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                    .toList();
            Set<String> usedSheetNames = new HashSet<>();
            int index = 1;
            for (Path image : images) {
                String name = sheetName(image, index++, usedSheetNames);
                createCaptureSheet(workbook, name, image);
            }
        }
    }

    /**
     * 1枚のPNGをExcelシートに貼り付ける。
     *
     * @param workbook 画像を追加するExcelブック
     * @param name     作成するシート名
     * @param image    貼り付けるPNGファイル
     * @throws IOException 画像ファイルを読み込めない場合
     */
    private void createCaptureSheet(
            XSSFWorkbook workbook, String name, Path image) throws IOException {
        XSSFSheet sheet = workbook.createSheet(name);
        XSSFRow title = sheet.createRow(0);
        XSSFCell titleCell = title.createCell(0);
        titleCell.setCellValue(name);
        titleCell.setCellStyle(headerStyle(workbook));

        int pictureIndex = workbook.addPicture(
                Files.readAllBytes(image), Workbook.PICTURE_TYPE_PNG);
        XSSFDrawing drawing = sheet.createDrawingPatriarch();
        XSSFClientAnchor anchor = workbook.getCreationHelper().createClientAnchor();
        anchor.setCol1(0);
        anchor.setRow1(2);
        XSSFPicture picture = drawing.createPicture(anchor, pictureIndex);
        picture.resize(0.75);
        sheet.setColumnWidth(0, 120 * 256);
    }

    /**
     * Excelのシート名制限に合わせ、禁止文字を置換して重複しない名前を作る。
     *
     * @param image     シート名の元にする画像ファイル
     * @param index     シート名の先頭に付ける連番
     * @param usedNames すでに使用したシート名
     * @return 31文字以内で重複しないシート名
     */
    private static String sheetName(
            Path image, int index, Set<String> usedNames) {
        String filename = image.getFileName().toString();
        String stem = filename.substring(0, filename.length() - 4)
                .replaceAll("[\\\\/?*\\[\\]:]", "_");
        String prefix = String.format("%02d_", index);
        String name = prefix + stem.substring(0,
                Math.min(stem.length(), 31 - prefix.length()));
        while (!usedNames.add(name)) {
            name = prefix + stem.substring(0,
                    Math.min(stem.length(), 28 - prefix.length()))
                    + "_" + usedNames.size();
        }
        return name;
    }

    /**
     * ファイルの拡張子が大文字小文字を問わずPNGか判定する。
     *
     * @param path 判定対象のファイル
     * @return PNGファイルならtrue
     */
    private static boolean isPng(Path path) {
        return path.getFileName().toString().toLowerCase().endsWith(".png");
    }

    /**
     * 文字列を行の先頭セルから順番に書き込む。
     *
     * @param row    書き込み先の行
     * @param values セルに設定する文字列
     */
    private static void setValues(Row row, List<String> values) {
        for (int i = 0; i < values.size(); i++) {
            row.createCell(i).setCellValue(values.get(i));
        }
    }

    /**
     * 表の見出し行すべてに共通の書式を設定する。
     *
     * @param workbook 書式を作成するExcelブック
     * @param row      書式を設定する行
     */
    private static void styleHeaderRow(XSSFWorkbook workbook, Row row) {
        var style = headerStyle(workbook);
        for (int i = 0; i < row.getLastCellNum(); i++) {
            row.getCell(i).setCellStyle(style);
        }
    }

    /**
     * 合否に応じた背景色と罫線を持つセル書式を作る。
     *
     * @param workbook 書式を作成するExcelブック
     * @param status   テストの状態
     * @return 状態に対応するセル書式
     */
    private static org.apache.poi.ss.usermodel.CellStyle statusStyle(
            XSSFWorkbook workbook, String status) {
        short color = switch (status) {
            case "PASS" -> IndexedColors.LIGHT_GREEN.getIndex();
            case "SKIP" -> IndexedColors.GREY_25_PERCENT.getIndex();
            case "PENDING" -> IndexedColors.LIGHT_YELLOW.getIndex();
            default -> IndexedColors.ROSE.getIndex();
        };
        var style = workbook.createCellStyle();
        style.setFillForegroundColor(color);
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
        return style;
    }

    /**
     * 緑色の背景、白い太字、中央揃えを持つ見出し用書式を作る。
     *
     * @param workbook 書式を作成するExcelブック
     * @return 見出し用のセル書式
     */
    private static org.apache.poi.ss.usermodel.CellStyle headerStyle(
            XSSFWorkbook workbook) {
        var style = workbook.createCellStyle();
        style.setFillForegroundColor(IndexedColors.DARK_GREEN.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
        style.setAlignment(HorizontalAlignment.CENTER);
        var font = workbook.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        style.setFont(font);
        return style;
    }
}
