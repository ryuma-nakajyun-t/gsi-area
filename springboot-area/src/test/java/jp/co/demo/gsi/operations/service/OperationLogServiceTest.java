package jp.co.demo.gsi.operations.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import jp.co.demo.gsi.isj.entity.IsjDownload;
import jp.co.demo.gsi.isj.service.IsjService;
import jp.co.demo.gsi.weather.model.WeatherDownloadRecord;
import jp.co.demo.gsi.weather.service.WeatherCsvRepository;
import jp.co.demo.gsi.weather.service.WeatherDatabaseException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

/**
 * 操作ログの統合、絞り込み、データソース障害時の表示情報を検証する。
 */
class OperationLogServiceTest {

    /**
     * 位置参照情報と気象データの履歴を日時降順で統合する。
     */
    @Test
    void mergesHistoriesInDescendingTimeOrder() {
        // 事前準備
        // 実行
        IsjService isjService = mock(IsjService.class);
        WeatherCsvRepository weatherRepository = mock(WeatherCsvRepository.class);
        when(isjService.findDownloads()).thenReturn(List.of(
                isjDownload("DONE", LocalDateTime.of(2026, 12, 27, 10, 0))));
        when(weatherRepository.findRecent()).thenReturn(List.of(
                weatherDownload(LocalDateTime.of(2026, 12, 28, 10, 0))));

        OperationLogService.OperationLogPage page =
                /**
                 * 指定処理を実行する。
                 */
                new OperationLogService(isjService, weatherRepository, new OperationLogRecorder())
                        .findPage("all", "all", 1);

        // 検証
        assertEquals(2, page.totalCount());
        // 検証
        assertEquals("weather", page.entries().get(0).systemKey());
        // 検証
        assertEquals("isj", page.entries().get(1).systemKey());
        // 検証
        assertEquals(1, page.firstItemNumber());
        
        // 検証
        assertEquals(2, page.lastItemNumber());
    }

    /**
     * 失敗状態の位置参照情報ログだけを抽出する。
     */
    @Test
    void filtersByFailureStatus() {
        // 事前準備
        // 実行
        IsjService isjService = mock(IsjService.class);
        WeatherCsvRepository weatherRepository = mock(WeatherCsvRepository.class);
        when(isjService.findDownloads()).thenReturn(List.of(
                isjDownload("FAILED", LocalDateTime.of(2026, 12, 27, 10, 0)),
                isjDownload("DONE", LocalDateTime.of(2026, 12, 27, 9, 0))));
        when(weatherRepository.findRecent()).thenReturn(List.of(
                weatherDownload(LocalDateTime.of(2026, 12, 28, 10, 0))));

        OperationLogService.OperationLogPage page =
                /**
                 * 指定処理を実行する。
                 */
                new OperationLogService(isjService, weatherRepository, new OperationLogRecorder())
                        .findPage("all", "failure", 1);

        // 検証
        assertEquals(1, page.totalCount());
        
        // 検証
        assertEquals("failure", page.entries().get(0).statusKey());
    }

    /**
     * 片方のDB参照が失敗しても、もう片方の履歴と警告を返す。
     */
    @Test
    void keepsAvailableHistoryWhenOneDatabaseIsUnavailable() {
        // 事前準備
        // 実行
        IsjService isjService = mock(IsjService.class);
        WeatherCsvRepository weatherRepository = mock(WeatherCsvRepository.class);
        when(isjService.findDownloads())
                .thenThrow(new DataAccessResourceFailureException("access denied"));
        when(weatherRepository.findRecent())
                .thenThrow(new WeatherDatabaseException("database unavailable", null));

        OperationLogService.OperationLogPage page =
                /**
                 * 指定処理を実行する。
                 */
                new OperationLogService(isjService, weatherRepository, new OperationLogRecorder())
                        .findPage("all", "all", 1);

        // 検証
        assertTrue(page.entries().isEmpty());
        // 検証
        assertEquals(2, page.warnings().size());
        // 検証
        assertTrue(page.warnings().get(0).contains("位置参照情報"));
        // 検証
        assertTrue(page.warnings().get(1).contains("気象データ"));
    }

    /**
     * テスト用の位置参照情報ダウンロード履歴を作る。
     *
     * @param status 記録する処理状態
     * @param startedAt 操作開始日時
     * @return 位置参照情報履歴
     */
    private static IsjDownload isjDownload(String status, LocalDateTime startedAt) {
        return new IsjDownload(
                1,
                "https://nlftp.mlit.go.jp/isj/dls/data/test.zip",
                "令和7年",
                "gaiku",
                "13",
                status,
                "test.zip",
                10,
                "FAILED".equals(status) ? "通信エラー" : null,
                startedAt,
                startedAt.plusMinutes(1));
    }

    /**
     * テスト用の気象データ登録履歴を作る。
     *
     * @param downloadedAt DB登録日時
     * @return 気象データ履歴
     */
    private static WeatherDownloadRecord weatherDownload(LocalDateTime downloadedAt) {
        return new WeatherDownloadRecord(
                "s47662",
                "東京",
                "44",
                LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 2),
                "precipitation",
                "weather.csv",
                "text/csv",
                downloadedAt,
                1024);
    }
}

