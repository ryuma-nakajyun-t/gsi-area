package jp.co.demo.area.service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import jp.co.demo.area.entity.IsjAddress;
import jp.co.demo.area.entity.IsjDownload;
import jp.co.demo.area.entity.IsjMunicipality;

/**
 * 位置参照情報の検索、登録履歴管理、SQL/ファイル出力を担当するサービス。
 */
@Service
public class IsjService {
    private static final int MAX_ARCHIVE_BYTES = 200 * 1024 * 1024;
    private static final Path ARCHIVE_ROOT = Path.of("data", "isj")
            .toAbsolutePath().normalize();

    private final JdbcTemplate jdbcTemplate;

    public IsjService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<IsjAddress> findAddresses(String keyword, String prefecture, String municipalityCode) {
        // 都道府県、市区町村、住所キーワードの条件を組み合わせて最大500件を取得する。
        String sql = """
                SELECT location.location_id AS isj_id,
                       location.survey_year,
                       location.level,
                       prefecture.prefecture_code,
                       prefecture.prefecture_name,
                       municipality.local_government_code,
                       municipality.local_government_name,
                       CONCAT_WS('', address.choaza_name,
                                     address.minor_name,
                                     address.block_number) AS address,
                       location.latitude,
                       location.longitude,
                       location.source_file_name
                FROM tbl_isj_location AS location
                JOIN tbl_isj_address AS address
                  ON address.address_id = location.address_id
                LEFT JOIN tbl_isj_municipality AS municipality
                  ON municipality.local_government_code =
                     address.local_government_code
                LEFT JOIN tbl_isj_prefecture AS prefecture
                  ON prefecture.prefecture_code =
                     municipality.prefecture_code
                WHERE (? IS NULL OR ? = '' OR municipality.prefecture_code = ? OR prefecture.prefecture_name LIKE CONCAT('%', ?, '%'))
                  AND (? IS NULL OR ? = '' OR municipality.local_government_code = ?)
                  AND (? IS NULL OR ? = '' OR CONCAT_WS('', address.choaza_name,
                                                          address.minor_name,
                                                          address.block_number) LIKE CONCAT('%', ?, '%')
                       OR municipality.local_government_name LIKE CONCAT('%', ?, '%')
                       OR municipality.local_government_code = ?)
                ORDER BY prefecture.prefecture_code,
                         municipality.local_government_code,
                         address.choaza_name
                LIMIT 500
                """;
        return jdbcTemplate.query(sql, (rs, row) -> new IsjAddress(
                rs.getLong("isj_id"),
                rs.getString("survey_year"),
                rs.getString("level"),
                rs.getString("prefecture_code"),
                rs.getString("prefecture_name"),
                rs.getString("local_government_code"),
                rs.getString("local_government_name"),
                rs.getString("address"),
                rs.getBigDecimal("latitude"),
                rs.getBigDecimal("longitude"),
                rs.getString("source_file_name")),
                prefecture, prefecture, prefecture, prefecture,
                municipalityCode, municipalityCode, municipalityCode,
                keyword, keyword, keyword, keyword, keyword);
    }

    public List<String> findPrefectureNames() {
        return jdbcTemplate.queryForList(
                "SELECT prefecture_name FROM tbl_isj_prefecture ORDER BY prefecture_name",
                String.class);
    }

    public List<IsjMunicipality> findMunicipalities() {
        return jdbcTemplate.query("""
                SELECT municipality.local_government_code,
                       prefecture.prefecture_name,
                       municipality.local_government_name
                FROM tbl_isj_municipality AS municipality
                JOIN tbl_isj_prefecture AS prefecture
                  ON prefecture.prefecture_code = municipality.prefecture_code
                ORDER BY prefecture.prefecture_code,
                         municipality.local_government_code
                """, (rs, row) -> new IsjMunicipality(
                rs.getString("local_government_code"),
                rs.getString("prefecture_name"),
                rs.getString("local_government_name")));
    }

    public List<String> findSurveyYears() {
        LinkedHashSet<String> years = new LinkedHashSet<>(
                IsjOfficialDownloadCatalog.SURVEY_YEARS);
        years.addAll(jdbcTemplate.queryForList("""
                SELECT survey_year FROM tbl_isj_download
                UNION
                SELECT survey_year FROM tbl_isj_location
                ORDER BY survey_year DESC
                """, String.class));
        return List.copyOf(years);
    }

    public List<IsjDownload> findDownloads() {
        return jdbcTemplate.query("""
                SELECT download_id, source_url, survey_year, level, prefecture_code, status,
                       source_file_name, imported_count, error_message, started_at, finished_at
                FROM tbl_isj_download
                ORDER BY started_at DESC
                LIMIT 100
                """, (rs, row) -> new IsjDownload(
                rs.getLong("download_id"),
                rs.getString("source_url"),
                rs.getString("survey_year"),
                rs.getString("level"),
                rs.getString("prefecture_code"),
                rs.getString("status"),
                rs.getString("source_file_name"),
                rs.getInt("imported_count"),
                rs.getString("error_message"),
                toLocalDateTime(rs.getTimestamp("started_at")),
                toLocalDateTime(rs.getTimestamp("finished_at"))));
    }

    public byte[] exportSql() {
        List<IsjAddress> addresses = jdbcTemplate.query("""
                SELECT location.location_id AS isj_id,
                       location.survey_year,
                       location.level,
                       prefecture.prefecture_code,
                       prefecture.prefecture_name,
                       municipality.local_government_code,
                       municipality.local_government_name,
                       CONCAT_WS('', address.choaza_name,
                                     address.minor_name,
                                     address.block_number) AS address,
                       location.latitude,
                       location.longitude,
                       location.source_file_name
                FROM tbl_isj_location AS location
                JOIN tbl_isj_address AS address
                  ON address.address_id = location.address_id
                LEFT JOIN tbl_isj_municipality AS municipality
                  ON municipality.local_government_code =
                     address.local_government_code
                LEFT JOIN tbl_isj_prefecture AS prefecture
                  ON prefecture.prefecture_code =
                     municipality.prefecture_code
                ORDER BY location.location_id
                """, (rs, row) -> new IsjAddress(
                rs.getLong("isj_id"),
                rs.getString("survey_year"),
                rs.getString("level"),
                rs.getString("prefecture_code"),
                rs.getString("prefecture_name"),
                rs.getString("local_government_code"),
                rs.getString("local_government_name"),
                rs.getString("address"),
                rs.getBigDecimal("latitude"),
                rs.getBigDecimal("longitude"),
                rs.getString("source_file_name")));

        StringBuilder sql = new StringBuilder(
                "USE prefdb;\nSET NAMES utf8mb4;\n\n"
                        + "SOURCE 07_normalize_tbl_isj.sql;\n\n");
        for (IsjAddress address : addresses) {
            if (address.prefectureCode() != null && address.prefectureName() != null) {
                sql.append("INSERT IGNORE INTO tbl_isj_prefecture ")
                        .append("(prefecture_code, prefecture_name) VALUES (")
                        .append(sqlString(address.prefectureCode())).append(", ")
                        .append(sqlString(address.prefectureName())).append(");\n");
            }
            if (address.prefectureCode() != null
                    && address.localGovernmentCode() != null
                    && address.localGovernmentName() != null) {
                sql.append("INSERT IGNORE INTO tbl_isj_municipality ")
                        .append("(local_government_code, prefecture_code, local_government_name) VALUES (")
                        .append(sqlString(address.localGovernmentCode())).append(", ")
                        .append(sqlString(address.prefectureCode())).append(", ")
                        .append(sqlString(address.localGovernmentName())).append(");\n");
            }
            sql.append("INSERT IGNORE INTO tbl_isj_address ")
                    .append("(local_government_code, choaza_name) VALUES (")
                    .append(sqlString(address.localGovernmentCode())).append(", ")
                    .append(sqlString(address.address())).append(");\n");
            sql.append("SET @isj_address_id = (SELECT address_id FROM tbl_isj_address ")
                    .append("WHERE local_government_code ")
                    .append(address.localGovernmentCode() == null ? "IS NULL "
                            : "= " + sqlString(address.localGovernmentCode()) + " ")
                    .append("AND choaza_name ")
                    .append(address.address() == null ? "IS NULL LIMIT 1);\n"
                            : "= " + sqlString(address.address()) + " LIMIT 1);\n");
            if (address.latitude() != null && address.longitude() != null) {
                sql.append("INSERT IGNORE INTO tbl_isj_location ")
                        .append("(address_id, survey_year, level, latitude, longitude, source_file_name) VALUES (")
                        .append("@isj_address_id, ")
                        .append(sqlString(address.surveyYear())).append(", ")
                        .append(sqlString(address.level())).append(", ")
                        .append(address.latitude().toPlainString()).append(", ")
                        .append(address.longitude().toPlainString()).append(", ")
                        .append(sqlString(address.sourceFileName())).append(");\n");
            }
        }
        return ("\ufeff" + sql).getBytes(StandardCharsets.UTF_8);
    }

    public DownloadResult downloadAndImport(
            String sourceUrl,
            String surveyYear,
            String level,
            String prefectureCode,
            String destinationSubdirectory,
            DownloadProgressListener progressListener) {
        URI source = validateOfficialZipUrl(sourceUrl);
        long downloadId = insertDownload(sourceUrl, surveyYear, level, prefectureCode);
        try {
            HttpClient client = HttpClient.newBuilder()
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .build();
            HttpResponse<InputStream> response = client.send(
                    HttpRequest.newBuilder(source)
                            .GET()
                            .header("User-Agent", "gsi-area/1.0")
                            .build(),
                    HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream responseBody = response.body()) {
                if (response.statusCode() < 200 || response.statusCode() >= 300) {
                    throw new IOException("HTTP " + response.statusCode());
                }
                URI responseUri = response.uri();
                if (!"https".equalsIgnoreCase(responseUri.getScheme())
                        || !"nlftp.mlit.go.jp".equalsIgnoreCase(responseUri.getHost())
                        || responseUri.getPort() != -1 && responseUri.getPort() != 443) {
                    throw new IOException("公式サイト以外へのリダイレクトは許可されていません。");
                }

                long contentLength = response.headers().firstValueAsLong("Content-Length")
                        .orElse(-1);
                byte[] bytes = readArchive(responseBody, contentLength, progressListener);
                Path archive = saveDownloadedArchive(
                        bytes, source, surveyYear, destinationSubdirectory);
                progressListener.update(bytes.length, bytes.length, "registering");
                int count = importArchive(bytes, surveyYear, level,
                        prefectureCode, archive.getFileName().toString());
                finishDownload(downloadId, "DONE", count, archive.toString(),
                        archive.getFileName().toString(), null);
                return new DownloadResult(true, archive.getFileName().toString(), count, null);
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            finishDownload(downloadId, "FAILED", 0, null, null, exception.getMessage());
            return new DownloadResult(false, null, 0, exception.getMessage());
        } catch (IOException | RuntimeException exception) {
            finishDownload(downloadId, "FAILED", 0, null, null, exception.getMessage());
            return new DownloadResult(false, null, 0, exception.getMessage());
        }
    }

    public void uploadAndImport(MultipartFile archive, String surveyYear, String level,
            String prefectureCode) {
        long downloadId = insertDownload("upload://" + archive.getOriginalFilename(),
                surveyYear, level, prefectureCode);
        try {
            byte[] bytes = archive.getBytes();
            Path saved = saveArchive(bytes, archive.getOriginalFilename());
            int count = importArchive(bytes, surveyYear, level, prefectureCode,
                    archive.getOriginalFilename());
            finishDownload(downloadId, "DONE", count, saved.toString(),
                    archive.getOriginalFilename(), null);
        } catch (Exception exception) {
            finishDownload(downloadId, "FAILED", 0, null, null, exception.getMessage());
        }
    }

    private long insertDownload(String sourceUrl, String surveyYear, String level,
            String prefectureCode) {
        jdbcTemplate.update("""
                INSERT INTO tbl_isj_download
                    (source_url, survey_year, level, prefecture_code, status)
                VALUES (?, ?, ?, ?, 'RUNNING')
                """, sourceUrl, surveyYear, level,
                prefectureCode == null || prefectureCode.isBlank() ? null : prefectureCode);
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private void finishDownload(long id, String status, int count, String archivePath,
            String sourceFileName, String errorMessage) {
        jdbcTemplate.update("""
                UPDATE tbl_isj_download
                SET status = ?, imported_count = ?, archive_path = ?,
                    source_file_name = ?, error_message = ?, finished_at = ?
                WHERE download_id = ?
                """, status, count, archivePath, sourceFileName, errorMessage,
                Timestamp.valueOf(LocalDateTime.now()), id);
    }

    private int importNormalizedRow(
            String surveyYear,
            String level,
            String selectedPrefectureCode,
            String prefectureName,
            String municipalityCode,
            String municipalityName,
            String addressName,
            BigDecimal latitude,
            BigDecimal longitude,
            String sourceFileName) {
        if (municipalityCode == null
                && municipalityName != null
                && prefectureName != null) {
            municipalityCode = jdbcTemplate.query("""
                    SELECT municipality.local_government_code
                    FROM tbl_local_government AS municipality
                    JOIN tbl_prefecture AS prefecture
                      ON prefecture.prefecture_code =
                         municipality.prefecture_code
                    WHERE prefecture.prefecture_name = ?
                      AND municipality.unit_name = ?
                    LIMIT 1
                    """, rs -> rs.next()
                    ? rs.getString("local_government_code")
                    : null,
                    prefectureName, municipalityName);
        }
        String prefectureCode = selectedPrefectureCode;
        if ((prefectureCode == null || prefectureCode.isBlank())
                && municipalityCode != null
                && municipalityCode.length() >= 2) {
            prefectureCode = municipalityCode.substring(0, 2);
        }

        if (prefectureCode != null && prefectureName != null) {
            jdbcTemplate.update("""
                    INSERT IGNORE INTO tbl_isj_prefecture
                        (prefecture_code, prefecture_name)
                    VALUES (?, ?)
                    """, prefectureCode, prefectureName);
        }

        if (municipalityCode != null
                && prefectureCode != null
                && municipalityName != null) {
            jdbcTemplate.update("""
                    INSERT IGNORE INTO tbl_isj_municipality
                        (local_government_code, prefecture_code, local_government_name)
                    VALUES (?, ?, ?)
                    """, municipalityCode, prefectureCode, municipalityName);
        }

        jdbcTemplate.update("""
                INSERT IGNORE INTO tbl_isj_address
                    (local_government_code, choaza_name)
                VALUES (?, ?)
                """, municipalityCode, addressName);

        Long addressId = jdbcTemplate.queryForObject("""
                SELECT address_id
                FROM tbl_isj_address
                WHERE local_government_code <=> ?
                  AND choaza_name <=> ?
                LIMIT 1
                """, Long.class, municipalityCode, addressName);

        int updated = jdbcTemplate.update("""
                INSERT IGNORE INTO tbl_isj_location
                    (address_id, survey_year, level, latitude, longitude, source_file_name)
                VALUES (?, ?, ?, ?, ?, ?)
                """, addressId, surveyYear, level, latitude, longitude, sourceFileName);
        return updated;
    }

    private Path saveArchive(byte[] bytes, String source) throws IOException {
        Path directory = ARCHIVE_ROOT;
        Files.createDirectories(directory);
        String name = Path.of(source).getFileName().toString();
        if (!name.toLowerCase().endsWith(".zip")) {
            name += ".zip";
        }
        name = System.currentTimeMillis() + "_" + name.replaceAll("[^A-Za-z0-9_.-]", "_");
        Path destination = directory.resolve(name);
        Files.write(destination, bytes);
        return destination;
    }

    /**
     * 公式ZIPを受信し、年度付きの名前で指定フォルダーへ保存する。
     *
     * @param sourceUrl               位置参照情報ZIPの公式直リンク
     * @param surveyYear              ZIPに付与する整備年度
     * @param destinationSubdirectory data/isj配下の保存先
     * @return 保存したZIPの絶対パス
     * @throws IOException ダウンロード先やファイルを書き込めない場合
     */
    private Path saveDownloadedArchive(
            byte[] bytes,
            URI sourceUrl,
            String surveyYear,
            String destinationSubdirectory) throws IOException {
        Path directory = resolveArchiveDirectory(destinationSubdirectory);
        Files.createDirectories(directory);

        String path = sourceUrl.getPath();
        String sourceName = Path.of(path).getFileName().toString();
        if (!sourceName.toLowerCase().endsWith(".zip")) {
            throw new IOException("ダウンロード元のファイルがZIPではありません。");
        }
        String baseName = sourceName.substring(0, sourceName.length() - 4);
        String safeYear = surveyYear.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_");
        String datedName = baseName + "_" + safeYear + ".zip";
        for (int suffix = 1; suffix < Integer.MAX_VALUE; suffix++) {
            String fileName = suffix == 1
                    ? datedName
                    : baseName + "_" + safeYear + "_" + suffix + ".zip";
            Path destination = directory.resolve(fileName);
            try {
                Files.write(destination, bytes,
                        StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
                return destination;
            } catch (FileAlreadyExistsException ignored) {
                // Keep existing downloads and choose a new unique filename.
            }
        }
        throw new IOException("一意な保存ファイル名を作成できませんでした。");
    }

    /**
     * 相対保存先をdata/isj配下に限定し、パストラバーサルを防ぐ。
     *
     * @param subdirectory ルート配下の保存先。空欄はdata/isj直下
     * @return 検証済みの絶対保存先
     */
    private static Path resolveArchiveDirectory(String subdirectory) {
        if (subdirectory == null || subdirectory.isBlank()) {
            return ARCHIVE_ROOT;
        }
        Path relative = Path.of(subdirectory.trim());
        if (relative.isAbsolute() || relative.getRoot() != null) {
            throw new IllegalArgumentException(
                    "保存先はdata/isj配下の相対フォルダーで指定してください。");
        }
        Path directory = ARCHIVE_ROOT.resolve(relative).normalize();
        if (!directory.startsWith(ARCHIVE_ROOT)) {
            throw new IllegalArgumentException(
                    "保存先はdata/isjフォルダーの外に指定できません。");
        }
        return directory;
    }

    /**
     * HTTPS応答を読み込み、バイト数を通知しながらZIPをメモリーに受信する。
     *
     * @param input            応答ストリーム
     * @param contentLength    応答ヘッダーにある全体サイズ。未指定は-1
     * @param progressListener 受信中の進捗通知先
     * @return 受信したZIPデータ
     * @throws IOException 読み込み失敗または上限超過の場合
     */
    private static byte[] readArchive(
            InputStream input,
            long contentLength,
            DownloadProgressListener progressListener) throws IOException {
        if (contentLength > MAX_ARCHIVE_BYTES) {
            throw new IOException("ZIPファイルは200MB以下にしてください。");
        }
        try (InputStream stream = input;
                ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[16 * 1024];
            long received = 0;
            int read;
            while ((read = stream.read(buffer)) != -1) {
                received += read;
                if (received > MAX_ARCHIVE_BYTES) {
                    throw new IOException("ZIPファイルは200MB以下にしてください。");
                }
                output.write(buffer, 0, read);
                progressListener.update(received, contentLength, "downloading");
            }
            return output.toByteArray();
        }
    }

    /**
     * URLが公式サイトの位置参照情報ZIP直リンクか確認する。
     *
     * @param sourceUrl 入力されたURL文字列
     * @return 検証済みURI
     */
    public static URI validateOfficialZipUrl(String sourceUrl) {
        URI uri;
        try {
            uri = URI.create(sourceUrl.trim()).normalize();
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("有効なZIP URLを入力してください。", exception);
        }
        if (!"https".equalsIgnoreCase(uri.getScheme())
                || !"nlftp.mlit.go.jp".equalsIgnoreCase(uri.getHost())
                || uri.getPort() != -1 && uri.getPort() != 443
                || uri.getRawUserInfo() != null
                || uri.getFragment() != null
                || uri.getPath() == null
                || !uri.getPath().startsWith("/isj/dls/data/")
                || !uri.getPath().toLowerCase().endsWith(".zip")) {
            throw new IllegalArgumentException(
                    "URLは国土地理院の位置参照情報ZIP直リンクにしてください。");
        }
        return uri;
    }

    /**
     * 保存先がdata/isj配下の相対フォルダーか検証する。
     *
     * @param subdirectory 保存先の相対フォルダー
     */
    public void validateArchiveSubdirectory(String subdirectory) {
        resolveArchiveDirectory(subdirectory);
    }

    /**
     * 1つのZIPの受信・登録中に通知される進捗情報。
     */
    @FunctionalInterface
    public interface DownloadProgressListener {
        /**
         * 受信バイト数と処理段階を通知する。
         *
         * @param receivedBytes 受信済みバイト数
         * @param totalBytes    Content-Length。未知の場合は-1
         * @param phase         downloadingまたはregistering
         */
        void update(long receivedBytes, long totalBytes, String phase);
    }

    /**
     * 1ファイル分のダウンロード・登録結果。
     *
     * @param succeeded     登録まで成功したか
     * @param fileName      保存したZIP名。失敗時はnull
     * @param importedCount 登録件数
     * @param errorMessage  失敗時の説明
     */
    public record DownloadResult(
            boolean succeeded,
            String fileName,
            int importedCount,
            String errorMessage) {
    }

    private int importArchive(byte[] archive, String surveyYear, String level,
            String prefectureCode, String sourceFileName) throws IOException {
        int imported = 0;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(archive))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    continue;
                }
                String name = entry.getName();
                if (!name.toLowerCase().endsWith(".csv")) {
                    continue;
                }
                byte[] csvBytes = zip.readAllBytes();
                for (String[] row : parseCsv(csvBytes, name)) {
                    BigDecimal latitude = decimalOrNull(row[4]);
                    BigDecimal longitude = decimalOrNull(row[5]);
                    if (latitude != null && longitude != null) {
                        imported += importNormalizedRow(
                                surveyYear,
                                level,
                                valueOrNull(prefectureCode),
                                valueOrNull(row[0]),
                                valueOrNull(row[1]),
                                valueOrNull(row[2]),
                                valueOrNull(row[3]),
                                latitude,
                                longitude,
                                name);
                    }
                }
            }
        }
        return imported;
    }

    private List<String[]> parseCsv(byte[] bytes, String fileName) {
        String text;
        if (looksLikeUtf8(bytes)) {
            text = new String(bytes, StandardCharsets.UTF_8).replace("\ufeff", "");
        } else {
            text = decodeOfficialCsv(bytes);
        }

        String[] lines = text.split("\\r?\\n");
        if (lines.length < 2) {
            return List.of();
        }
        List<String[]> result = new ArrayList<>();
        String[] header = splitCsv(lines[0]);
        int prefectureName = column(header, "都道府県名", "都道府県", "県名");
        int governmentCode = column(header, "市区町村コード", "自治体コード");
        int governmentName = column(header, "市区町村名", "市区町村");
        int address = column(header, "大字・丁目名", "大字町丁目名", "町字", "字", "住所");
        int minorName = column(header, "小字・通称名");
        int blockNumber = column(header, "街区符号・地番");
        int latitude = column(header, "緯度");
        int longitude = column(header, "経度");

        if (longitude < 0 || latitude < 0) {
            return List.of();
        }
        for (int i = 1; i < lines.length; i++) {
            if (lines[i].trim().isEmpty()) {
                continue;
            }
            String[] values = splitCsv(lines[i]);
            String addressValue = joinAddress(
                    at(values, address),
                    at(values, minorName),
                    at(values, blockNumber));
            result.add(new String[] {
                    at(values, prefectureName),
                    at(values, governmentCode),
                    at(values, governmentName),
                    addressValue,
                    at(values, latitude),
                    at(values, longitude)
            });
        }
        return result;
    }

    private String decodeOfficialCsv(byte[] bytes) {
        String euc = new String(bytes, Charset.forName("EUC-JP"));
        if (euc.contains("都道府県")) {
            return euc;
        }
        return new String(bytes, Charset.forName("Shift_JIS"));
    }

    private String joinAddress(String... parts) {
        List<String> values = new ArrayList<>();
        for (String part : parts) {
            if (part != null && !part.isBlank()) {
                values.add(part.trim());
            }
        }
        return values.isEmpty() ? null : String.join("", values);
    }

    private String sqlString(String value) {
        if (value == null) {
            return "NULL";
        }
        return "'" + value.replace("\\", "\\\\").replace("'", "''") + "'";
    }

    private boolean looksLikeUtf8(byte[] bytes) {
        try {
            String text = new String(bytes, StandardCharsets.UTF_8);
            return text.indexOf('\uFFFD') < 0;
        } catch (RuntimeException exception) {
            return false;
        }
    }

    private String[] splitCsv(String line) {
        List<String> values = new ArrayList<>();
        StringBuilder value = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    value.append('"');
                    i++;
                } else {
                    quoted = !quoted;
                }
            } else if (c == ',' && !quoted) {
                values.add(value.toString().trim());
                value.setLength(0);
            } else {
                value.append(c);
            }
        }
        values.add(value.toString().trim());
        return values.toArray(String[]::new);
    }

    private int column(String[] header, String... names) {
        for (int i = 0; i < header.length; i++) {
            for (String name : names) {
                if (header[i].contains(name)) {
                    return i;
                }
            }
        }
        return -1;
    }

    private String at(String[] values, int index) {
        return index >= 0 && index < values.length ? values[index] : null;
    }

    private String valueOrNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private BigDecimal decimalOrNull(String value) {
        try {
            return value == null || value.isBlank()
                    ? null
                    : new BigDecimal(value);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private LocalDateTime toLocalDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }
}
