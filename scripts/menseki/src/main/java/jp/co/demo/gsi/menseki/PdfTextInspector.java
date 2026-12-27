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

public final class PdfTextInspector {

    private PdfTextInspector() {
    }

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
