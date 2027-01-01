package jp.co.demo.gsi.weather.service;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;
import java.util.stream.Collectors;

import jp.co.demo.gsi.weather.model.WeatherDownloadRecord;
import jp.co.demo.gsi.weather.model.WeatherDownloadPage;
import jp.co.demo.gsi.weather.model.WeatherOperationsSummary;
import jp.co.demo.gsi.weather.model.WeatherStation;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;

/**
 * 気象データファイルをMySQLに登録し、運用画面向けの情報を検索する。
 */
@Repository
public class WeatherCsvRepository {

    private static final String UPSERT_SQL = """
            INSERT INTO tbl_jma_weather_download
                (station_code, station_name, region_code, start_date, end_date,
                 element_codes, file_name, content_type, file_content, downloaded_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)
            ON DUPLICATE KEY UPDATE
                station_name = VALUES(station_name),
                region_code = VALUES(region_code),
                file_name = VALUES(file_name),
                content_type = VALUES(content_type),
                file_content = VALUES(file_content),
                downloaded_at = CURRENT_TIMESTAMP
            """;

    private static final String SELECT_COLUMNS = """
            station_code,
            station_name,
            region_code,
            start_date,
            end_date,
            element_codes,
            file_name,
            content_type,
            downloaded_at,
            OCTET_LENGTH(file_content) AS file_size_bytes
            """;

    private final String url;
    private final String username;
    private final String password;

    /**
     * MySQL接続設定を読み込んでリポジトリを生成する。
     *
     * @param url      JDBC接続URL
     * @param username DBユーザー名
     * @param password DBパスワード
     */
    public WeatherCsvRepository(
            @Value("${weather.database.url:}") String url,
            @Value("${weather.database.username:}") String username,
            @Value("${weather.database.password:}") String password) {
        this.url = url;
        this.username = username;
        this.password = password;
    }

    /**
     * 気象データファイルを複合キーで登録または更新する。
     *
     * @param station      観測所情報
     * @param startDate    取得期間の開始日
     * @param endDate      取得期間の終了日
     * @param elementCodes 取得した気象項目コード
     * @param download     保存するCSVまたはZIP
     * @throws IllegalStateException    DB接続設定が不足している場合
     * @throws WeatherDatabaseException DBへの登録に失敗した場合
     */
    public void upsert(
            WeatherStation station,
            LocalDate startDate,
            LocalDate endDate,
            List<String> elementCodes,
            WeatherDownload download) {
        assertConfigured();

        String normalizedCodes = new TreeSet<>(elementCodes).stream()
                .collect(Collectors.joining(","));
        try (Connection connection = DriverManager.getConnection(url, username, password)) {
            connection.setAutoCommit(false);
            try (PreparedStatement statement = connection.prepareStatement(UPSERT_SQL)) {
                statement.setString(1, station.id());
                statement.setString(2, station.name());
                statement.setString(3, station.regionId());
                statement.setObject(4, startDate);
                statement.setObject(5, endDate);
                statement.setString(6, normalizedCodes);
                statement.setString(7, download.fileName());
                statement.setString(8, download.contentType());
                statement.setBytes(9, download.content());
                statement.executeUpdate();
                connection.commit();
            } catch (SQLException exception) {
                rollback(connection, exception);
                throw exception;
            }
        } catch (SQLException exception) {
            throw new WeatherDatabaseException(
                    "気象データをMySQLへ登録できませんでした。接続設定とテーブルを確認してください。",
                    exception);
        }
    }

    /**
     * 登録済みファイルのメタデータを登録日時の降順ですべて取得する。
     *
     * @return 登録済みファイルのメタデータ一覧
     * @throws IllegalStateException    DB接続設定が不足している場合
     * @throws WeatherDatabaseException DBからの読み込みに失敗した場合
     */
    public List<WeatherDownloadRecord> findAll() {
        assertConfigured();
        String sql = """
                SELECT
                       """ + SELECT_COLUMNS + """

                FROM tbl_jma_weather_download
                ORDER BY downloaded_at DESC,
                         station_name,
                         start_date DESC
                """;
        List<WeatherDownloadRecord> records = new ArrayList<>();
        try (Connection connection = DriverManager.getConnection(url, username, password);
                PreparedStatement statement = connection.prepareStatement(sql);
                ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                records.add(toRecord(resultSet));
            }
            return List.copyOf(records);
        } catch (SQLException exception) {
            throw new WeatherDatabaseException(
                    "登録済みの気象データを読み込めませんでした。接続設定とテーブルを確認してください。",
                    exception);
        }
    }

    /**
     * 操作ログ画面向けに、登録済みファイルの直近100件を取得する。
     *
     * @return 登録日時の新しい順に並んだ最大100件
     * @throws IllegalStateException    DB接続設定が不足している場合
     * @throws WeatherDatabaseException DBからの読み込みに失敗した場合
     */
    public List<WeatherDownloadRecord> findRecent() {
        assertConfigured();
        String sql = """
                SELECT
                       """ + SELECT_COLUMNS + """

                FROM tbl_jma_weather_download
                ORDER BY downloaded_at DESC,
                         station_name,
                         start_date DESC
                LIMIT 100
                """;
        List<WeatherDownloadRecord> records = new ArrayList<>();
        try (Connection connection = DriverManager.getConnection(url, username, password);
                PreparedStatement statement = connection.prepareStatement(sql);
                ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                records.add(toRecord(resultSet));
            }
            return List.copyOf(records);
        } catch (SQLException exception) {
            throw new WeatherDatabaseException(
                    "直近の気象データ登録履歴を読み込めませんでした。接続設定とテーブルを確認してください。",
                    exception);
        }
    }

    /**
     * 運用画面向けに登録件数と最終登録情報を集計する。
     *
     * @return DB登録件数、最終登録観測所、最終登録日時
     * @throws IllegalStateException    DB接続設定が不足している場合
     * @throws WeatherDatabaseException DBからの集計に失敗した場合
     */
    public WeatherOperationsSummary findOperationsSummary() {
        assertConfigured();
        String sql = """
                SELECT COUNT(*) AS total_downloads,
                       (SELECT station_name
                        FROM tbl_jma_weather_download
                        ORDER BY downloaded_at DESC, station_code, start_date DESC
                        LIMIT 1) AS latest_station_name,
                       MAX(downloaded_at) AS latest_downloaded_at
                FROM tbl_jma_weather_download
                """;
        try (Connection connection = DriverManager.getConnection(url, username, password);
                PreparedStatement statement = connection.prepareStatement(sql);
                ResultSet resultSet = statement.executeQuery()) {
            resultSet.next();
            Timestamp latestDownloadedAt = resultSet.getTimestamp("latest_downloaded_at");
            return new WeatherOperationsSummary(
                    resultSet.getLong("total_downloads"),
                    resultSet.getString("latest_station_name"),
                    latestDownloadedAt == null ? null : latestDownloadedAt.toLocalDateTime());
        } catch (SQLException exception) {
            throw new WeatherDatabaseException(
                    "気象データの運用状況を読み込めませんでした。接続設定とテーブルを確認してください。",
                    exception);
        }
    }

    /**
     * 観測所と対象期間で絞り込んだ登録ファイルをページ単位で取得する。
     * 対象期間の条件は登録ファイルの取得期間との重なりで判定する。
     *
     * @param stationQuery  観測所名またはコードの部分一致条件。空欄の場合は無条件
     * @param periodStart   検索対象期間の開始日。{@code null} の場合は下限なし
     * @param periodEnd     検索対象期間の終了日。{@code null} の場合は上限なし
     * @param requestedPage 要求する1始まりのページ番号。範囲外は有効な範囲に補正する
     * @param pageSize      1ページあたりの件数
     * @return ページ情報と該当するファイル一覧
     * @throws IllegalArgumentException ページサイズが1未満の場合
     * @throws IllegalStateException    DB接続設定が不足している場合
     * @throws WeatherDatabaseException DB検索に失敗した場合
     */
    public WeatherDownloadPage findPage(
            String stationQuery,
            LocalDate periodStart,
            LocalDate periodEnd,
            long requestedPage,
            int pageSize) {
        assertConfigured();
        if (pageSize < 1) {
            throw new IllegalArgumentException("ページサイズは1以上にしてください");
        }

        QueryFilter filter = createFilter(stationQuery, periodStart, periodEnd);
        String countSql = """
                SELECT
                       COUNT(*)
                FROM tbl_jma_weather_download
                """ + filter.whereClause();
        String pageSql = """
                SELECT
                       """ + SELECT_COLUMNS + """

                FROM tbl_jma_weather_download
                """ + filter.whereClause() + """
                ORDER BY downloaded_at DESC,
                         station_name,
                         start_date DESC
                LIMIT ? OFFSET ?
                """;
        try (Connection connection = DriverManager.getConnection(url, username, password)) {
            long totalCount = count(connection, countSql, filter.parameters());
            long totalPages = Math.max(1, (totalCount + pageSize - 1) / pageSize);
            long pageNumber = Math.min(Math.max(1, requestedPage), totalPages);
            long offset = (pageNumber - 1) * pageSize;
            List<WeatherDownloadRecord> records = new ArrayList<>();
            try (PreparedStatement statement = connection.prepareStatement(pageSql)) {
                int nextParameter = setFilterParameters(statement, filter.parameters());
                statement.setInt(nextParameter++, pageSize);
                statement.setLong(nextParameter, offset);
                try (ResultSet resultSet = statement.executeQuery()) {
                    while (resultSet.next()) {
                        records.add(toRecord(resultSet));
                    }
                }
            }
            return new WeatherDownloadPage(
                    records, pageNumber, pageSize, totalCount, totalPages);
        } catch (SQLException exception) {
            throw new WeatherDatabaseException(
                    "登録済みの気象データを検索できませんでした。接続設定とテーブルを確認してください。",
                    exception);
        }
    }

    /**
     * 複合キーに一致する登録ファイルのメタデータを取得する。
     *
     * @param stationCode  気象庁の観測所コード
     * @param startDate    取得期間の開始日
     * @param endDate      取得期間の終了日
     * @param elementCodes 取得した気象項目コード
     * @return 一致するデータ。存在しない場合は空
     * @throws IllegalStateException    DB接続設定が不足している場合
     * @throws WeatherDatabaseException DB検索に失敗した場合
     */
    public Optional<WeatherDownloadRecord> findByKey(
            String stationCode,
            LocalDate startDate,
            LocalDate endDate,
            String elementCodes) {
        assertConfigured();
        String sql = """
                SELECT
                       """ + SELECT_COLUMNS + """

                FROM tbl_jma_weather_download
                WHERE station_code = ?
                  AND start_date = ?
                  AND end_date = ?
                  AND element_codes = ?
                """;
        try (Connection connection = DriverManager.getConnection(url, username, password);
                PreparedStatement statement = connection.prepareStatement(sql)) {
            setKey(statement, stationCode, startDate, endDate, elementCodes);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next()
                        ? Optional.of(toRecord(resultSet))
                        : Optional.empty();
            }
        } catch (SQLException exception) {
            throw new WeatherDatabaseException(
                    "気象データの詳細を読み込めませんでした。接続設定とテーブルを確認してください。",
                    exception);
        }
    }

    /**
     * 複合キーに一致するCSVまたはZIPの内容を取得する。
     *
     * @param stationCode  気象庁の観測所コード
     * @param startDate    取得期間の開始日
     * @param endDate      取得期間の終了日
     * @param elementCodes 取得した気象項目コード
     * @return 保存ファイル。存在しない場合は空
     * @throws IllegalStateException    DB接続設定が不足している場合
     * @throws WeatherDatabaseException DB検索に失敗した場合
     */
    public Optional<WeatherDownload> findFile(
            String stationCode,
            LocalDate startDate,
            LocalDate endDate,
            String elementCodes) {
        assertConfigured();
        String sql = """
                SELECT file_name, content_type, file_content
                FROM tbl_jma_weather_download
                WHERE station_code = ? AND start_date = ? AND end_date = ? AND element_codes = ?
                """;
        try (Connection connection = DriverManager.getConnection(url, username, password);
                PreparedStatement statement = connection.prepareStatement(sql)) {
            setKey(statement, stationCode, startDate, endDate, elementCodes);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next()
                        ? Optional.of(new WeatherDownload(
                                resultSet.getString("file_name"),
                                resultSet.getString("content_type"),
                                resultSet.getBytes("file_content"),
                                0))
                        : Optional.empty();
            }
        } catch (SQLException exception) {
            throw new WeatherDatabaseException(
                    "登録済みの気象データファイルを読み込めませんでした。接続設定とテーブルを確認してください。",
                    exception);
        }
    }

    /**
     * DB接続に必要な設定が読み込まれていることを確認する。
     *
     * @throws IllegalStateException JDBC URLまたはユーザー名が未設定の場合
     */
    public void assertConfigured() {
        if (url.isBlank() || username.isBlank()) {
            throw new IllegalStateException(
                    "WEATHER_DB_URL と WEATHER_DB_USERNAME を設定してください");
        }
    }

    /**
     * 検索結果の1行を気象データファイルのメタデータに変換する。
     *
     * @param resultSet 変換対象のDB検索結果
     * @return DB行から生成したメタデータ
     * @throws SQLException DB列の読み込みに失敗した場合
     */
    private WeatherDownloadRecord toRecord(ResultSet resultSet) throws SQLException {
        Timestamp downloadedAt = resultSet.getTimestamp("downloaded_at");
        return new WeatherDownloadRecord(
                resultSet.getString("station_code"),
                resultSet.getString("station_name"),
                resultSet.getString("region_code"),
                resultSet.getDate("start_date").toLocalDate(),
                resultSet.getDate("end_date").toLocalDate(),
                resultSet.getString("element_codes"),
                resultSet.getString("file_name"),
                resultSet.getString("content_type"),
                downloadedAt.toLocalDateTime(),
                resultSet.getLong("file_size_bytes"));
    }

    /**
     * 気象データテーブルの複合キーをSQL文に設定する。
     *
     * @param statement    キーを設定するSQL文
     * @param stationCode  気象庁の観測所コード
     * @param startDate    取得期間の開始日
     * @param endDate      取得期間の終了日
     * @param elementCodes 取得した気象項目コード
     * @throws SQLException SQLパラメーターの設定に失敗した場合
     */
    private void setKey(
            PreparedStatement statement,
            String stationCode,
            LocalDate startDate,
            LocalDate endDate,
            String elementCodes) throws SQLException {
        statement.setString(1, stationCode);
        statement.setObject(2, startDate);
        statement.setObject(3, endDate);
        statement.setString(4, elementCodes);
    }

    /**
     * 検索条件からSQLのWHERE句とバインド値を組み立てる。
     *
     * @param stationQuery 観測所名またはコードの部分一致条件
     * @param periodStart  検索対象期間の開始日
     * @param periodEnd    検索対象期間の終了日
     * @return WHERE句とSQLパラメーターの組
     */
    private QueryFilter createFilter(
            String stationQuery,
            LocalDate periodStart,
            LocalDate periodEnd) {
        StringBuilder whereClause = new StringBuilder(" WHERE 1 = 1");
        List<Object> parameters = new ArrayList<>();
        if (stationQuery != null && !stationQuery.isBlank()) {
            whereClause.append(" AND (station_name LIKE ? OR station_code LIKE ?)");
            String pattern = "%" + stationQuery.trim() + "%";
            parameters.add(pattern);
            parameters.add(pattern);
        }
        if (periodStart != null) {
            whereClause.append(" AND end_date >= ?");
            parameters.add(periodStart);
        }
        if (periodEnd != null) {
            whereClause.append(" AND start_date <= ?");
            parameters.add(periodEnd);
        }
        return new QueryFilter(whereClause.toString(), List.copyOf(parameters));
    }

    /**
     * 指定されたSQLとパラメーターで対象行数を取得する。
     *
     * @param connection 利用するDB接続
     * @param sql        件数を取得するSQL文
     * @param parameters SQLに設定するバインド値
     * @return 条件に一致する行数
     * @throws SQLException 件数の取得に失敗した場合
     */
    private long count(
            Connection connection,
            String sql,
            List<Object> parameters) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            setFilterParameters(statement, parameters);
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return resultSet.getLong(1);
            }
        }
    }

    /**
     * 検索条件をSQL文に順番に設定し、次のパラメーター番号を返す。
     *
     * @param statement  検索条件を設定するSQL文
     * @param parameters SQLに設定するバインド値
     * @return 次に使用する1始まりのパラメーター番号
     * @throws SQLException SQLパラメーターの設定に失敗した場合
     */
    private int setFilterParameters(
            PreparedStatement statement,
            List<Object> parameters) throws SQLException {
        for (int index = 0; index < parameters.size(); index++) {
            statement.setObject(index + 1, parameters.get(index));
        }
        return parameters.size() + 1;
    }

    /**
     * 登録失敗時にトランザクションを取り消す。
     * ロールバック自体の失敗は元の例外に抑制例外として追加する。
     *
     * @param connection        ロールバックするDB接続
     * @param originalException 登録時に発生した元の例外
     */
    private void rollback(Connection connection, SQLException originalException) {
        try {
            connection.rollback();
        } catch (SQLException rollbackException) {
            originalException.addSuppressed(rollbackException);
        }
    }

    /**
     * SQL検索条件と、そのWHERE句に対応するバインド値。
     *
     * @param whereClause SQLのWHERE句
     * @param parameters  WHERE句に設定する順序付きの値
     */
    private record QueryFilter(String whereClause, List<Object> parameters) {
    }
}

