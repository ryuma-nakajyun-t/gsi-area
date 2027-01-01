package jp.co.demo.gsi.menseki;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

/**
 * PDFを指定DPIのRGB PNGへレンダリングし、Windows OCRへ渡せる画像を生成する。
 */
public final class PdfPageRenderer {

    /**
     * インスタンス生成を許可しないユーティリティコンストラクター。
     */
    private PdfPageRenderer() {
    }

    /**
     * PDFの指定ページ範囲をPNG画像へレンダリングする。
     *
     * @param args PDFパス、出出力ディレクトリ、DPI、任意の開始・終了ページ
     * @throws IOException PDFの読み込みまたはPNGへの書き込みに失敗した場合
     * @throws IllegalArgumentException 引数、DPI、またはページ範囲が不正な場合
     */
    public static void main(String[] args) throws IOException {
        if (args.length != 3 && args.length != 5) {
            throw new IllegalArgumentException(
                    "Usage: PdfPageRenderer <pdf> <output-directory> <dpi> [first-page last-page]");
        }
        Path pdfPath = Path.of(args[0]);
        Path outputDirectory = Path.of(args[1]);
        int dpi = Integer.parseInt(args[2]);
        int firstPage = args.length == 5 ? Integer.parseInt(args[3]) : 1;
        int requestedLastPage = args.length == 5 ? Integer.parseInt(args[4]) : 0;
        if (dpi < 100 || dpi > 600) {
            throw new IllegalArgumentException("DPI must be between 100 and 600");
        }
        Files.createDirectories(outputDirectory);

        try (PDDocument document = Loader.loadPDF(pdfPath.toFile())) {
            int lastPage = requestedLastPage == 0 ? document.getNumberOfPages() : requestedLastPage;
            if (firstPage < 1 || firstPage > lastPage || lastPage > document.getNumberOfPages()) {
                throw new IllegalArgumentException("Invalid page range");
            }
            PDFRenderer renderer = new PDFRenderer(document);
            for (int page = firstPage - 1; page < lastPage; page++) {
                Path output = outputDirectory.resolve(String.format("page-%04d.png", page + 1));
                if (!ImageIO.write(renderer.renderImageWithDPI(page, dpi, ImageType.RGB),
                        "png", output.toFile())) {
                    throw new IOException("PNG writer is unavailable");
                }
            }
            System.out.printf("Rendered pages %d-%d from %s%n",
                    firstPage, lastPage, pdfPath.getFileName());
        }
    }
}
