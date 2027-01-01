package jp.co.demo.gsi.menseki;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;

/**
 * PDFからテキスト層を抽出し、文字数やページ数を確認する診断ユーティリティ。
 */
public final class PdfTextInspector {

    /**
     * インスタンス生成を許可しないユーティリティコンストラクター。
     */
    private PdfTextInspector() {
    }

    /**
     * 単一PDFのテキストを出力するか、ディレクトリ内の面積調PDF一覧を要約表示する。
     *
     * @param args 単一指定時はPDFパスとテキスト出力パス、
     *             ディレクトリ指定時は面積調PDFディレクトリ
     * @throws IOException              PDFまたは出力ファイルの読み書きに失敗した場合
     * @throws IllegalArgumentException 引数形式が不正な場合
     */
    public static void main(String[] args) throws IOException {
        if (args.length == 1 && Files.isDirectory(Path.of(args[0]))) {
            try (Stream<Path> files = Files.list(Path.of(args[0]))) {
                files.filter(path -> path.getFileName().toString().matches("GSI-menseki\\d{8}\\.pdf"))
                        .sorted()
                        .forEach(PdfTextInspector::printTextSummary);
            }
            return;
        }
        if (args.length != 2) {
            throw new IllegalArgumentException(
                    "Usage: PdfTextInspector <pdf> <text-output> | <pdf-directory>");
        }
        try (PDDocument document = Loader.loadPDF(new File(args[0]))) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            String text = stripper.getText(document);
            Files.writeString(Path.of(args[1]), text, StandardCharsets.UTF_8);
            System.out.printf("pages=%d characters=%d%n", document.getNumberOfPages(), text.length());
        }
    }

    /**
     * PDFごとのページ数と文字数を出力する。
     *
     * @param pdfPath 対象PDF
     * @throws java.io.UncheckedIOException PDFの読み込みに失敗した場合
     */
    private static void printTextSummary(Path pdfPath) {
        try (PDDocument document = Loader.loadPDF(pdfPath.toFile())) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            System.out.printf("%s pages=%d characters=%d%n",
                    pdfPath.getFileName(), document.getNumberOfPages(),
                    stripper.getText(document).length());
        } catch (IOException exception) {
            throw new java.io.UncheckedIOException(exception);
        }
    }
}
