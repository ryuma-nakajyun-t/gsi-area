package jp.co.demo.gsi.menseki;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;

/**
 * 面積調本編PDFまたはその日本語OCRテキストから、
 * 調査日・都道府県・市区町村・面積・備考を抽出する。
 */
public final class PdfSurveyExtractor {

    private static final List<String> PREFECTURES = List.of(
            "北海道", "青森県", "岩手県", "宮城県", "秋田県", "山形県", "福島県",
            "茨城県", "栃木県", "群馬県", "埼玉県", "千葉県", "東京都", "神奈川県",
            "新潟県", "富山県", "石川県", "福井県", "山梨県", "長野県", "岐阜県",
            "静岡県", "愛知県", "三重県", "滋賀県", "京都府", "大阪府", "兵庫県",
            "奈良県", "和歌山県", "鳥取県", "島根県", "岡山県", "広島県", "山口県",
            "徳島県", "香川県", "愛媛県", "高知県", "福岡県", "佐賀県", "長崎県",
            "熊本県", "大分県", "宮崎県", "鹿児島県", "沖縄県");
    private static final Pattern CODE = Pattern.compile(
            "(?<![\\d,.、A-Za-z])(?<code>\\d{2,3})(?![\\d,.、A-Za-z])");
    private static final Pattern OCR_CODE = Pattern.compile(
            "^\\s*(?<code>\\d{2,3})(?=\\s|[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}])");
    private static final Pattern AREA = Pattern.compile(
            "(?<boundary>(?:境\\s*)+(?:界\\s*)+(?:(?:未\\s*)+(?:定\\s*)+)?)|(?<mark>[*＊]?)(?<area>\\d{1,3}(?:\\s*,\\s*\\d{3})*\\s*\\.\\s*\\d+)(?<ref>[a-zａ-ｚ]*)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern UNIT_NAME = Pattern.compile(
            "^\\s*(?<name>[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}々〆ヶヵー・（）()「」]+(?:市|区|町|村))(?=\\s|$)");
    private static final Pattern OCR_CODE_PREFIX = Pattern.compile(
            "^\\s*(?<code>[0-9lI](?:\\s*[0-9lI]){1,2})(?<rest>\\s*[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}].*)$");
    private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.BASIC_ISO_DATE;
    private static final String AUTHOR = "master";

    /**
     * インスタンス生成を許可しないユーティリティコンストラクター。
     */
    private PdfSurveyExtractor() {
    }

    /**
     * 1ファイルまたはディレクトリ内の本編PDFを抽出し、TSVへ出力する。
     *
     * @param args 入力PDFまたはディレクトリ、出力TSV、任意のOCRテキストディレクトリ
     * @throws IOException              PDFが見つからない、市区町村件数が不足、
     *                                  テキスト層・OCRテキストが使用不能、または出力に失敗した場合
     * @throws IllegalArgumentException 引数の個数が不正な場合
     */
    public static void main(String[] args) throws IOException {
        if (args.length < 2 || args.length > 3) {
            throw new IllegalArgumentException(
                    "Usage: PdfSurveyExtractor <pdf-or-directory> <tsv-output> [ocr-text-directory]");
        }
        Path input = Path.of(args[0]);
        Path ocrTextDirectory = args.length == 3 ? Path.of(args[2]) : null;
        List<Path> pdfs;
        if (Files.isDirectory(input)) {
            try (Stream<Path> files = Files.list(input)) {
                pdfs = files
                        .filter(Files::isRegularFile)
                        .filter(path -> path.getFileName().toString()
                                .matches("GSI-menseki\\d{8}\\.pdf"))
                        .sorted()
                        .toList();
            }
        } else {
            pdfs = List.of(input);
        }
        if (pdfs.isEmpty()) {
            throw new IOException("No main report PDFs found in " + input);
        }

        List<SurveyRecord> records = new ArrayList<>();
        for (Path pdf : pdfs) {
            List<SurveyRecord> surveyRecords = extract(pdf, ocrTextDirectory);
            long municipalities = surveyRecords.stream()
                    .filter(record -> record.unitType().equals("MUNICIPALITY"))
                    .count();
            if (municipalities < 1_000) {
                throw new IOException("Too few municipality records extracted from "
                        + pdf.getFileName() + ": " + municipalities);
            }
            System.out.printf("%s: 47 prefectures, %d municipalities%n",
                    pdf.getFileName(), municipalities);
            records.addAll(surveyRecords);
        }

        StringBuilder tsv = new StringBuilder(
                "survey_date\tprefecture_code\tlocal_government_code\tunit_type\tunit_name\tarea_km2\tarea_note\n");
        for (SurveyRecord record : records) {
            tsv.append(record.surveyDate()).append('\t')
                    .append(record.prefectureCode()).append('\t')
                    .append(record.localGovernmentCode()).append('\t')
                    .append(record.unitType()).append('\t')
                    .append(record.unitName()).append('\t')
                    .append(record.areaKm2() == null ? "" : record.areaKm2().toPlainString()).append('\t')
                    .append(record.areaNote() == null ? "" : record.areaNote()).append('\n');
        }
        Files.writeString(Path.of(args[1]), tsv, StandardCharsets.UTF_8);
        System.out.printf("Wrote %d rows from %d PDFs to %s%n",
                records.size(), pdfs.size(), args[1]);
    }

    /**
     * テキスト層を持たない可能性を含め、PDFから面積調レコードを抽出する。
     *
     * @param pdfPath 抽出対象の面積調PDF
     * @return 都道府県と市区町村の抽出レコード
     * @throws IOException PDFの読み込みまたはレコード抽出に失敗した場合
     */
    static List<SurveyRecord> extract(Path pdfPath) throws IOException {
        return extract(pdfPath, null);
    }

    /**
     * PDFまたは対応するOCRテキストから面積調レコードを抽出する。
     *
     * @param pdfPath          抽出対象の面積調PDF。ファイル名から調査日を復元する
     * @param ocrTextDirectory スキャンPDF用OCRテキストのディレクトリ。テキスト層が十分な場合は不要
     * @return 都道府県47行と市区町村レコードを含む抽出結果
     * @throws IOException テキスト層・OCRテキスト・章構造・自治体コード・面積の抽出に失敗した場合
     */
    static List<SurveyRecord> extract(Path pdfPath, Path ocrTextDirectory) throws IOException {
        LocalDate surveyDate = surveyDateFromFileName(pdfPath.getFileName().toString());
        String text;
        boolean ocrText = false;
        try (PDDocument document = Loader.loadPDF(pdfPath.toFile())) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            text = stripper.getText(document);
        }
        Path ocrTextPath = ocrTextDirectory == null
                ? null
                : ocrTextDirectory.resolve(
                        pdfPath.getFileName().toString().replaceFirst("\\.pdf$", ".txt"));
        boolean hasOcrText = ocrTextPath != null && Files.isRegularFile(ocrTextPath);
        if (text.length() < 10_000 || hasOcrText) {
            if (!hasOcrText) {
                throw new IOException("PDF has no usable text layer: " + pdfPath
                        + ". Generate Japanese OCR text and pass its directory.");
            }
            text = Files.readString(ocrTextPath, StandardCharsets.UTF_8);
            ocrText = true;
        }

        String[] lines = Normalizer.normalize(text, Normalizer.Form.NFKC).split("\\R");
        int firstDataLine = findChapterLine(lines);
        Map<String, SurveyRecord> records = new LinkedHashMap<>();
        int prefectureCode = 0;
        String prefectureName = null;
        boolean inMunicipalityChapter = false;
        boolean inPrefectureTable = false;

        for (int lineNumber = firstDataLine; lineNumber < lines.length; lineNumber++) {
            String line = ocrText ? normalizeOcrCodePrefix(lines[lineNumber]) : lines[lineNumber];
            String compactLine = line.replaceAll("\\s+", "");
            if (prefectureCode == 47
                    && (compactLine.matches("^付[0-9一二三四五六七八九].*")
                            || compactLine.startsWith("湖沼面積")
                            || compactLine.startsWith("島面積"))) {
                break;
            }

            if (!inMunicipalityChapter) {
                inMunicipalityChapter = true;
            }

            if (compactLine.startsWith("市区町村別面積")
                    || compactLine.startsWith("市区町村別面積調")
                    || compactLine.startsWith("境界未定")
                    || compactLine.startsWith("新たに生じた土地")) {
                inPrefectureTable = false;
                continue;
            }

            for (int i = 0; i < PREFECTURES.size(); i++) {
                String name = PREFECTURES.get(i);
                String header = String.format("%02d%s", i + 1, name);
                String shortHeader = Integer.toString(i + 1) + name;
                if (compactLine.startsWith(header) || compactLine.startsWith(shortHeader)) {
                    prefectureCode = i + 1;
                    prefectureName = name;
                    inPrefectureTable = true;
                    break;
                }
                if (compactLine.equals(name)) {
                    prefectureCode = i + 1;
                    prefectureName = name;
                    inPrefectureTable = true;
                    break;
                }
            }

            if (prefectureCode == 0 || prefectureName == null || !inPrefectureTable) {
                continue;
            }

            List<MatcherRegion> regions = new ArrayList<>();
            if (ocrText) {
                Matcher codeMatcher = OCR_CODE.matcher(line);
                if (codeMatcher.find()) {
                    regions.add(new MatcherRegion(
                            codeMatcher.start("code"),
                            codeMatcher.end("code"),
                            codeMatcher.group("code")));
                }
            } else {
                Matcher codeMatcher = CODE.matcher(line);
                while (codeMatcher.find()) {
                    regions.add(new MatcherRegion(
                            codeMatcher.start("code"),
                            codeMatcher.end("code"),
                            codeMatcher.group("code")));
                }
            }

            for (int i = 0; i < regions.size(); i++) {
                MatcherRegion region = regions.get(i);
                int end = i + 1 < regions.size() ? regions.get(i + 1).start() : line.length();
                String remainder = line.substring(region.end(), end);
                if (region.code().length() == 2) {
                    addPrefectureRecord(
                            records, surveyDate, prefectureCode, prefectureName, remainder);
                } else {
                    addMunicipalityRecord(
                            records, surveyDate, prefectureCode, region.code(), remainder);
                }
            }
        }

        long foundPrefectures = records.values().stream()
                .filter(record -> record.unitType().equals("PREFECTURE"))
                .count();
        if (foundPrefectures != PREFECTURES.size()) {
            throw new IOException(
                    "Expected 47 prefecture rows in " + pdfPath + " but found " + foundPrefectures);
        }
        return List.copyOf(records.values());
    }

    /**
     * 面積調本文の第III章開始行をテキスト行一覧から検索する。
     *
     * @param lines NFKC正規化済みのPDFテキスト行
     * @return 第III章本文の次行インデックス
     * @throws IOException 第III章が見つからない場合
     */
    private static int findChapterLine(String[] lines) throws IOException {
        int chapterLine = -1;
        for (int i = 0; i < lines.length; i++) {
            String compact = lines[i].replaceAll("\\s+", "");
            if (compact.equals("第III章市区町村別面積")
                    || compact.equals("第III章市区・町村別面積")
                    || compact.equals("第III章")
                    || compact.equals("III.市区町村別面積")
                    || compact.equals("III市区町村別面積")
                    || compact.startsWith("第III章市区")
                    || compact.startsWith("III.市区町村別面積")
                    || compact.startsWith("III市区町村別面積")) {
                chapterLine = i;
            }
        }
        if (chapterLine >= 0) {
            return chapterLine + 1;
        }
        throw new IOException("市区町村別面積の章が見つかりません");
    }

    /**
     * OCR行の先頭に誤認識された自治体コードを正規化する。
     *
     * @param line OCRで抽出した行
     * @return 数字またはl/Iを含むコード接頭辞を正規化した行
     */
    private static String normalizeOcrCodePrefix(String line) {
        Matcher matcher = OCR_CODE_PREFIX.matcher(line);
        if (!matcher.matches()) {
            return line;
        }
        String code = matcher.group("code")
                .replaceAll("\\s+", "")
                .replace('l', '1')
                .replace('I', '1');
        return code + matcher.group("rest");
    }

    /**
     * 都道府県行の後続文字列から都道府県面積と参考備考を抽出する。
     *
     * @param records        抽出済みレコードの格納先
     * @param date           面積調査日
     * @param prefectureCode 都道府県コード
     * @param prefectureName 都道府県名
     * @param remainder      コードに続く行の残り部分
     * @throws IOException 面積文字列の数値変換に失敗した場合
     */
    private static void addPrefectureRecord(
            Map<String, SurveyRecord> records,
            LocalDate date,
            int prefectureCode,
            String prefectureName,
            String remainder) throws IOException {
        String normalized = remainder.replaceAll("\\s+", "");
        if (!normalized.startsWith(prefectureName)) {
            return;
        }
        String afterName = normalized.substring(prefectureName.length());
        Matcher areaMatcher = AREA.matcher(afterName);
        if (!areaMatcher.find() || areaMatcher.group("boundary") != null) {
            return;
        }
        String code = localGovernmentCode(prefectureCode, 0);
        putRecord(records, new SurveyRecord(
                date,
                prefectureCode,
                code,
                "PREFECTURE",
                prefectureName,
                new BigDecimal(areaMatcher.group("area").replace(",", "")),
                referenceNote(areaMatcher)));
    }

    /**
     * 市区町村行から標準地域コード、名称、面積、境界未定または参考備考を抽出する。
     *
     * @param records        抽出済みレコードの格納先
     * @param date           面積調査日
     * @param prefectureCode 所属都道府県コード
     * @param printedCode    PDFに印刷された市区町村コード
     * @param remainder      コードに続く名称・面積の残り部分
     * @throws IOException 面積を認識できない、または数値変換に失敗した場合
     */
    private static void addMunicipalityRecord(
            Map<String, SurveyRecord> records,
            LocalDate date,
            int prefectureCode,
            String printedCode,
            String remainder) throws IOException {
        Matcher nameMatcher = UNIT_NAME.matcher(remainder);
        if (!nameMatcher.find()) {
            return;
        }
        String name = nameMatcher.group("name");
        String afterName = remainder.substring(nameMatcher.end());
        String areaText = normalizeOcrDecimalDigits(afterName);
        Matcher areaMatcher = AREA.matcher(areaText);
        BigDecimal area = null;
        String note = null;
        if (areaMatcher.find()) {
            if (areaMatcher.group("boundary") == null) {
                area = new BigDecimal(areaMatcher.group("area").replaceAll("[,\\s]", ""));
                note = referenceNote(areaMatcher);
            } else {
                note = "境界未定";
            }
        } else {
            throw new IOException("Municipality area is not recognizable for code "
                    + localGovernmentCode(prefectureCode, Integer.parseInt(printedCode))
                    + "; name=" + codePoints(name)
                    + "; remainder=" + codePoints(remainder));
        }
        int localCode = Integer.parseInt(printedCode);
        String code = localGovernmentCode(prefectureCode, localCode);
        putRecord(records, new SurveyRecord(
                date, prefectureCode, code, "MUNICIPALITY", name, area, note));
    }

    /**
     * 面積パターンの注記記号または参照文字から備考を判定する。
     *
     * @param areaMatcher 面積部分に一致した正規表現マッチ
     * @return 注記がある場合は{@code 参考}、なければ{@code null}
     */
    private static String referenceNote(Matcher areaMatcher) {
        String mark = areaMatcher.group("mark");
        String reference = areaMatcher.group("ref");
        return (mark != null && !mark.isBlank()) || (reference != null && !reference.isBlank())
                ? "参考"
                : null;
    }

    /**
     * OCR誤認識による小数点・桁区切り・数字の誤読を正規化する。
     *
     * @param value OCRで抽出した面積周辺の文字列
     * @return 小数点を含む正規化済み文字列
     */
    private static String normalizeOcrDecimalDigits(String value) {
        value = value.replaceAll("(?<=\\d)[、．](?=\\d)", ".");
        value = value.replaceAll("(?<=\\d)[コー](?=\\d)", ".1");
        value = value.replaceAll("(?<=\\.)ー(?=\\d)", "1");
        value = value.replaceAll("(?<=\\d),(?=\\d{2}(?:\\s|[a-zａ-ｚ]|$))", ".");
        Matcher decimalOnes = Pattern.compile(
                "(\\.\\s*)([lLIi]{1,2})(?=\\s|[\\p{IsHan}])").matcher(value);
        value = decimalOnes.replaceAll(match -> match.group(1) + "1".repeat(match.group(2).length()));
        value = value.replaceAll("(?<![A-Za-z])([lLIi]+)(?=\\s*\\.\\s*\\d)", "1");
        value = value.replace("九九", "99");
        Pattern misplacedOnes = Pattern.compile("(?<=\\.)[lLIi]+(?=\\s|$)");
        Matcher matcher = misplacedOnes.matcher(value);
        StringBuffer normalized = new StringBuffer();
        while (matcher.find()) {
            matcher.appendReplacement(normalized, "1".repeat(matcher.group().length()));
        }
        matcher.appendTail(normalized);
        return normalized.toString();
    }

    /**
     * 抽出レコードを標準地域コードと名称をキーに登録し、重複内容の矛盾を検査する。
     *
     * @param records 抽出済みレコード
     * @param record  登録候補
     * @throws IOException 同一キーに異なる内容のレコードが既に存在する場合
     */
    private static void putRecord(Map<String, SurveyRecord> records, SurveyRecord record)
            throws IOException {
        String key = record.localGovernmentCode() + "\u0000" + record.unitName();
        SurveyRecord previous = records.putIfAbsent(key, record);
        if (previous != null && !previous.equals(record)) {
            throw new IOException("Conflicting duplicate local-government code: "
                    + record.localGovernmentCode()
                    + "; sameName=" + previous.unitName().equals(record.unitName())
                    + "; previousName=" + codePoints(previous.unitName())
                    + "; currentName=" + codePoints(record.unitName())
                    + "; sameArea=" + java.util.Objects.equals(previous.areaKm2(), record.areaKm2())
                    + "; sameNote=" + java.util.Objects.equals(previous.areaNote(), record.areaNote()));
        }
    }

    /**
     * 文字列をデバッグ用のUnicodeコードポイント列へ変換する。
     *
     * @param value 表示対象文字列
     * @return ハイフン区切りの16進コードポイント列
     */
    private static String codePoints(String value) {
        return value.codePoints()
                .mapToObj(codePoint -> Integer.toHexString(codePoint))
                .collect(java.util.stream.Collectors.joining("-"));
    }

    /**
     * 都道府県コードと市区町村コードから標準地域コードを生成する。
     *
     * @param prefectureCode 都道府県コード
     * @param localCode      市区町村コード。都道府県レコードは0
     * @return {@code 都道府県コード×1000+市区町村コード}の文字列
     */
    private static String localGovernmentCode(int prefectureCode, int localCode) {
        return Integer.toString(prefectureCode * 1000 + localCode);
    }

    /**
     * 面積調PDFのファイル名から調査日を復元する。
     *
     * @param fileName {@code GSI-mensekiYYYYMMDD.pdf}形式のファイル名
     * @return PDF名に含まれる調査日
     * @throws IllegalArgumentException ファイル名形式が不正な場合
     */
    private static LocalDate surveyDateFromFileName(String fileName) {
        Matcher matcher = Pattern.compile("GSI-menseki(\\d{8})\\.pdf").matcher(fileName);
        if (!matcher.matches()) {
            throw new IllegalArgumentException("Unexpected survey PDF name: " + fileName);
        }
        return LocalDate.parse(matcher.group(1), FILE_DATE);
    }

    /**
     * PDFテキスト行内で自治体コードが開始・終了した文字範囲とコードを保持する。
     *
     * @param start コードの開始位置
     * @param end   コードの終了位置
     * @param code  抽出したコード文字列
     */
    private record MatcherRegion(int start, int end, String code) {
    }

    /**
     * 面積調の抽出レコード。
     *
     * @param surveyDate          調査日
     * @param prefectureCode      所属都道府県コード
     * @param localGovernmentCode 標準地域コード
     * @param unitType            都道府県または市区町村区分
     * @param unitName            都道府県名または自治体名
     * @param areaKm2             面積。認識不能または境界未定の場合は{@code null}
     * @param areaNote            参考または境界未定などの備考
     */
    record SurveyRecord(
            LocalDate surveyDate,
            int prefectureCode,
            String localGovernmentCode,
            String unitType,
            String unitName,
            BigDecimal areaKm2,
            String areaNote) {
    }
}
