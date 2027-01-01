package jp.co.demo.gsi.isj.service;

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

import jp.co.demo.gsi.isj.entity.IsjAddress;
import jp.co.demo.gsi.isj.entity.IsjDownload;
import jp.co.demo.gsi.isj.entity.IsjMunicipality;

/**
 * 位置参照情報の検索、登録履歴管理、SQL/ファイル出力を担当するサービス。
 */
@Service
public class IsjService {
    private static final int MAX_ARCHIVE_BYTES = 200 * 1024 * 1024;
    private static final Path ARCHIVE_ROOT = Path.of("data", "isj")
            .toAbsolutePath().normalize();

    private final JdbcTemplate jdbcTemplate;

    /**
     * 位置参照情報データベースへのアクセスに使うJDBCテンプレートを設定する。
     *
     * @param jdbcTemplate 位置参照情報のSQL検索・更新に使うJDBCテンプレート
     */
    public IsjService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 住所、都道府県名または自治体コードで絞り込んだ位置参照情報を最大500件取得する。
     *
     * @param keyword 住所または市区町村名・コードの検索文字列
     * @param prefecture 都道府県コードまたは都道府県名の検索条件
     * @param municipalityCode 自治体コードの完全一致条件
     * @return 位置参照情報の検索結果
     */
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

    /**
     * 登録済み位置参照情報に含まれる都道府県名を昇順で取得する。
     *
     * @return 都道府県名一覧
     */
    public List<String> findPrefectureNames() {
        return jdbcTemplate.queryForList(
                """
                SELECT
                       prefecture_name
                FROM tbl_isj_prefecture
                ORDER BY prefecture_name
                """,
                String.class);
    }

    /**
     * 登録済み自治体の標準地域コード、都道府県名、市区町村名を取得する。
     *
     * @return 都道府県コードと自治体コード順の自治体一覧
     */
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

    /**
     * 公式カタログの年度とダウンロード・登録履歴にある年度をまとめて返す。
     *
     * @return 重複を除いた整備年度一覧
     */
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

    /**
     * 開始日時の新しい順に位置参照情報の取得・登録履歴を最大100件取得する。
     *
     * @return 直近の取得・登録履歴
     */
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
                // JDBCの日時列を画面表示用の日時型へ変換する。
                toLocalDateTime(rs.getTimestamp("started_at")),
                // 終了日時が未設定の実行中履歴はnullのまま扱う。
                toLocalDateTime(rs.getTimestamp("finished_at"))));
    }

    /**
     * 登録済み住所と座標をUTF-8 BOM付きのSQLスクリプトへ変換する。
     *
     * @return データベースへ位置参照情報を登録するSQLバイト列
     */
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

    /**
     * 公式ZIPを取得し、保存・展開・登録した結果を履歴へ記録する。
     *
     * @param sourceUrl 公式サイトのZIP直リンク
     * @param surveyYear ZIPに付与する整備年度
     * @param level 位置参照情報のデータレベル
     * @param prefectureCode 対象都道府県コード。全国の場合は空欄
     * @param destinationSubdirectory data/isj配下の保存先
     * @param progressListener 受信とDB登録の進捗通知先
     * @return 取得・登録の成否、ファイル名、件数またはエラーを含む結果
     */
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
                // 取得・登録結果と保存先を履歴へ反映する。
                finishDownload(downloadId, "DONE", count, archive.toString(),
                        archive.getFileName().toString(), null);
                return new DownloadResult(true, archive.getFileName().toString(), count, null);
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            // 中断を記録してから呼び出し側へ中断状態を返す。
            finishDownload(downloadId, "FAILED", 0, null, null, exception.getMessage());
            return new DownloadResult(false, null, 0, exception.getMessage());
        } catch (IOException | RuntimeException exception) {
            // 通信・登録エラーを履歴へ記録し、ジョブ結果として返す。
            finishDownload(downloadId, "FAILED", 0, null, null, exception.getMessage());
            return new DownloadResult(false, null, 0, exception.getMessage());
        }
    }

    /**
     * アップロードされた位置参照情報ZIPを保存してデータベースへ取り込む。
     *
     * @param archive 位置参照情報ZIP
     * @param surveyYear ZIPに付与する整備年度
     * @param level データレベル
     * @param prefectureCode 対象都道府県コード。全国の場合は空欄
     */
    public void uploadAndImport(MultipartFile archive, String surveyYear, String level,
            String prefectureCode) {
        long downloadId = insertDownload("upload://" + archive.getOriginalFilename(),
                surveyYear, level, prefectureCode);
        try {
            byte[] bytes = archive.getBytes();
            Path saved = saveArchive(bytes, archive.getOriginalFilename());
            int count = importArchive(bytes, surveyYear, level, prefectureCode,
                    archive.getOriginalFilename());
            // 取り込み結果と保存先を履歴へ反映する。
            finishDownload(downloadId, "DONE", count, saved.toString(),
                    archive.getOriginalFilename(), null);
        } catch (Exception exception) {
            // アップロード処理の失敗を履歴に残す。
            finishDownload(downloadId, "FAILED", 0, null, null, exception.getMessage());
        }
    }

    /**
     * 位置参照情報のダウンロード履歴にRUNNING状態の行を作成する。
     *
     * @param sourceUrl ZIPの取得元URLまたはアップロード識別子
     * @param surveyYear 整備年度
     * @param level データレベル
     * @param prefectureCode 対象都道府県コード。空欄の場合はnullを保存する
     * @return 作成した履歴のID
     */
    private long insertDownload(String sourceUrl, String surveyYear, String level,
            String prefectureCode) {
        jdbcTemplate.update("""
                INSERT INTO tbl_isj_download
                    (source_url, survey_year, level, prefecture_code, status)
                -- Create the download history in the running state.
                VALUES (?, ?, ?, ?, 'RUNNING')
                """, sourceUrl, surveyYear, level,
                prefectureCode == null || prefectureCode.isBlank() ? null : prefectureCode);
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    /**
     * ダウンロード履歴に最終状態、登録件数、保存先、ファイル名、エラーを記録する。
     *
     * @param id 更新する履歴ID
     * @param status 終了状態
     * @param count 登録件数
     * @param archivePath 保存先パス。失敗時はnull
     * @param sourceFileName 取得またはアップロードしたファイル名
     * @param errorMessage エラー内容。成功時はnull
     */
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

    /**
     * 位置参照CSVの1行を正規化し、自治体・住所・位置レコードへ登録する。
     *
     * @param surveyYear 整備年度
     * @param level データレベル
     * @param selectedPrefectureCode 選択された都道府県コード
     * @param prefectureName CSVの都道府県名
     * @param municipalityCode CSVまたは自治体表から得た標準地域コード
     * @param municipalityName CSVの市区町村名
     * @param addressName 連結した住所
     * @param latitude 緯度
     * @param longitude 経度
     * @param sourceFileName ZIP内のCSVファイル名
     * @return 新しく位置テーブルへ登録された行数
     */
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
                    -- Add the prefecture if it is not already registered.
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
                -- Add the location if it is not already registered.
                VALUES (?, ?, ?, ?, ?, ?)
                """, addressId, surveyYear, level, latitude, longitude, sourceFileName);
        return updated;
    }

    /**
     * アップロードされたZIPをdata/isj直下へ一意なファイル名で保存する。
     *
     * @param bytes ZIPファイルの内容
     * @param source 元ファイル名
     * @return 保存したファイルのパス
     * @throws IOException 保存先の作成またはファイル書き込みに失敗した場合
     */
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
     * 公式ZIPを年度付きのファイル名で指定フォルダーへ保存する。
     *
     * @param bytes 保存するZIPの内容
     * @param sourceUrl 位置参照情報ZIPの公式直リンク
     * @param surveyYear ZIPに付与する整備年度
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
        // インポート元がUTF-8ならBOMを除去してそのまま扱う。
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

    /**
     * ZIP内のCSVファイルを順に読み込み、位置参照情報をデータベースへ登録する。
     *
     * @param archive ZIPファイルの内容
     * @param surveyYear ZIPに付与する整備年度
     * @param level データレベル
     * @param prefectureCode 対象都道府県コード
     * @param sourceFileName ZIPの保存ファイル名
     * @return 新規に登録した位置情報の行数
     * @throws IOException ZIPを読み取れない場合
     */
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

    /**
     * 位置参照情報CSVを文字コード判定後に解析し、住所・座標列を共通形式へ並べる。
     *
     * @param bytes CSV本文
     * @param fileName ZIP内のCSVファイル名
     * @return 都道府県名、自治体コード・名、住所、緯度、経度の行一覧
     */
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
                    // 大字・丁目などの住所本体を読み込む。
                    at(values, address),
                    // 小字・通称名がある場合は住所本体に続ける。
                    at(values, minorName),
                    // 街区符号・地番がある場合は末尾に加える。
                    at(values, blockNumber));
            result.add(new String[] {
                    at(values, prefectureName),
                    at(values, governmentCode),
                    at(values, governmentName),
                    addressValue,
                    // 緯度・経度は個別列を保ち、後続のDB登録で使用する。
                    at(values, latitude),
                    at(values, longitude)
            });
        }
        return result;
    }

    /**
     * CSV文字コードをEUC-JPとして読み、文字化けが疑われる場合はShift_JISで読む。
     *
     * @param bytes CSVファイルのバイト列
     * @return 文字列へ変換したCSV
     */
    private String decodeOfficialCsv(byte[] bytes) {
        String euc = new String(bytes, Charset.forName("EUC-JP"));
        if (euc.contains("都道府県")) {
            return euc;
        }
        return new String(bytes, Charset.forName("Shift_JIS"));
    }

    /**
     * 空でない住所要素を前後空白を除いて連結する。
     *
     * @param parts 連結する住所要素
     * @return 連結した住所。要素がない場合はnull
     */
    private String joinAddress(String... parts) {
        List<String> values = new ArrayList<>();
        for (String part : parts) {
            if (part != null && !part.isBlank()) {
                values.add(part.trim());
            }
        }
        return values.isEmpty() ? null : String.join("", values);
    }

    /**
     * SQL文字列リテラルを作り、nullはSQLのNULLとして表現する。
     *
     * @param value SQLへ出力する値
     * @return SQLのNULLまたはエスケープ済み文字列リテラル
     */
    private String sqlString(String value) {
        if (value == null) {
            return "NULL";
        }
        return "'" + value.replace("\\", "\\\\").replace("'", "''") + "'";
    }

    /**
     * UTF-8として復号した際に置換文字がないか調べる。
     *
     * @param bytes 判定するCSVバイト列
     * @return UTF-8として読めると推定される場合は{@code true}
     */
    private boolean looksLikeUtf8(byte[] bytes) {
        try {
            String text = new String(bytes, StandardCharsets.UTF_8);
            return text.indexOf('\uFFFD') < 0;
        } catch (RuntimeException exception) {
            return false;
        }
    }

    /**
     * 引用符内のカンマと二重引用符のエスケープを考慮してCSV行を分割する。
     *
     * @param line 分割するCSV行
     * @return 前後空白を除いた列値
     */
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

    /**
     * ヘッダー列のうち候補名のいずれかを含む列を探す。
     *
     * @param header CSVヘッダー列
     * @param names 列名候補
     * @return 一致列のインデックス。見つからない場合は-1
     */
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

    /**
     * 指定インデックスの値を取得し、範囲外ならnullを返す。
     *
     * @param values CSV行の列値
     * @param index 読み取る列インデックス
     * @return 該当値。範囲外ならnull
     */
    private String at(String[] values, int index) {
        return index >= 0 && index < values.length ? values[index] : null;
    }

    /**
     * nullまたは空白だけの文字列をnullへ正規化する。
     *
     * @param value 正規化する値
     * @return 空欄の場合はnull、それ以外は元の値
     */
    private String valueOrNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    /**
     * 数値文字列をBigDecimalに変換し、空欄または数値以外はnullを返す。
     *
     * @param value 変換する数値文字列
     * @return 変換結果。空欄または数値として不正な場合はnull
     */
    private BigDecimal decimalOrNull(String value) {
        try {
            return value == null || value.isBlank()
                    ? null
                    : new BigDecimal(value);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    /**
     * SQLのTimestampをLocalDateTimeに変換し、nullをそのまま返す。
     *
     * @param timestamp SQL日時値
     * @return 変換した日時。入力がnullならnull
     */
    private LocalDateTime toLocalDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }
}

