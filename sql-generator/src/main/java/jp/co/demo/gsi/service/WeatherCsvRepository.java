package jp.co.demo.gsi.service;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.TreeSet;
import java.util.stream.Collectors;

import jp.co.demo.gsi.model.WeatherStation;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;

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

    private final String url;
    private final String username;
    private final String password;

    public WeatherCsvRepository(
            @Value("${weather.database.url:}") String url,
            @Value("${weather.database.username:}") String username,
            @Value("${weather.database.password:}") String password) {
        this.url = url;
        this.username = username;
        this.password = password;
    }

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

    public void assertConfigured() {
        if (url.isBlank() || username.isBlank()) {
            throw new IllegalStateException(
                    "WEATHER_DB_URL と WEATHER_DB_USERNAME を設定してください");
        }
    }

    private void rollback(Connection connection, SQLException originalException) {
        try {
            connection.rollback();
        } catch (SQLException rollbackException) {
            originalException.addSuppressed(rollbackException);
        }
    }
}
