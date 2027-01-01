package jp.co.demo.evidence;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.util.IOUtils;
import org.apache.poi.xssf.usermodel.XSSFCell;
import org.apache.poi.xssf.usermodel.XSSFClientAnchor;
import org.apache.poi.xssf.usermodel.XSSFDrawing;
import org.apache.poi.xssf.usermodel.XSSFRow;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * 全画面キャプチャをトリミングせずExcelへ埋め込む。
 */
final class AllScreensWorkbookWriter {
    /**
     * キャプチャ一覧シートと画像シートを作成する。
     */
    void write(List<AllScreensCapture.CaptureResult> captures, Path output)
            throws Exception {
        Files.createDirectories(output.getParent());
        IOUtils.setByteArrayMaxOverride(100_000_000);
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            XSSFSheet index = workbook.createSheet("一覧");
            XSSFRow header = index.createRow(0);
            setValues(header, List.of("画面", "ルート", "HTTP状態", "元PNG"));
            styleHeader(workbook, header);

            int rowNumber = 1;
            int indexImageRow = 2;
            for (AllScreensCapture.CaptureResult capture : captures) {
                XSSFRow row = index.createRow(rowNumber++);
                setValues(row, List.of(
                        capture.sheetName(),
                        capture.route(),
                        Integer.toString(capture.status()),
                        capture.image().toAbsolutePath().toString()));

                XSSFDrawing indexDrawing = index.getDrawingPatriarch();
                if (indexDrawing == null) {
                    indexDrawing = index.createDrawingPatriarch();
                }
                int indexPicture = workbook.addPicture(
                        Files.readAllBytes(capture.image()),
                        Workbook.PICTURE_TYPE_PNG);
                XSSFClientAnchor indexAnchor = workbook.getCreationHelper().createClientAnchor();
                indexAnchor.setCol1(0);
                indexAnchor.setRow1(indexImageRow);
                indexDrawing.createPicture(indexAnchor, indexPicture).resize(0.25);
                indexImageRow += 35;

                XSSFSheet sheet = workbook.createSheet(sheetName(capture.sheetName()));
                XSSFRow title = sheet.createRow(0);
                title.createCell(0).setCellValue(capture.sheetName());
                styleHeader(workbook, title);
                XSSFRow details = sheet.createRow(1);
                details.createCell(0).setCellValue(
                        "ルート: " + capture.route()
                                + "  HTTP: " + capture.status());

                int pictureIndex = workbook.addPicture(
                        Files.readAllBytes(capture.image()),
                        Workbook.PICTURE_TYPE_PNG);
                XSSFDrawing drawing = sheet.createDrawingPatriarch();
                XSSFClientAnchor anchor = workbook.getCreationHelper().createClientAnchor();
                anchor.setCol1(0);
                anchor.setRow1(3);
                drawing.createPicture(anchor, pictureIndex).resize(0.50);
            }

            index.setColumnWidth(0, 32 * 256);
            index.setColumnWidth(1, 48 * 256);
            index.setColumnWidth(2, 12 * 256);
            index.setColumnWidth(3, 100 * 256);

            try (var stream = Files.newOutputStream(output)) {
                workbook.write(stream);
            }
        }
    }

    private static String sheetName(String name) {
        return name.replaceAll("[\\\\/?*\\[\\]:]", "_");
    }

    private static void setValues(Row row, List<String> values) {
        for (int i = 0; i < values.size(); i++) {
            row.createCell(i).setCellValue(values.get(i));
        }
    }

    private static void styleHeader(
            XSSFWorkbook workbook, Row row) {
        var style = workbook.createCellStyle();
        style.setFillForegroundColor(IndexedColors.LIGHT_BLUE.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setAlignment(HorizontalAlignment.CENTER);
        style.setBorderBottom(BorderStyle.THIN);
        row.forEach(cell -> cell.setCellStyle(style));
    }
}
