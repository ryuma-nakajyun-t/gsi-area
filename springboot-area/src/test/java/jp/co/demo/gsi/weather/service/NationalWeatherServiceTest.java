package jp.co.demo.gsi.weather.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import jp.co.demo.gsi.weather.model.WeatherDownloadForm;
import org.junit.jupiter.api.Test;

class NationalWeatherServiceTest {

    /**
     * 指定処理を実行する。
     */
    @Test
    void requiresStationSelectionBeforeDownloading() {
        // 事前準備
        // 実行
        JmaStationCatalogClient stationCatalogClient = mock(JmaStationCatalogClient.class);
        WeatherDataDownloadService downloadService = mock(WeatherDataDownloadService.class);
        WeatherCsvRepository csvRepository = mock(WeatherCsvRepository.class);
        NationalWeatherService service =
                /**
                 * 指定処理を実行する。
                 */
                new NationalWeatherService(stationCatalogClient, downloadService, csvRepository);

        // 検証
        assertThrows(
                IllegalArgumentException.class,
                () -> service.download(
                        /**
                         * 指定処理を実行する。
                         */
                        new WeatherDownloadForm(),
                        "11",
                        ""));
        verifyNoInteractions(stationCatalogClient, downloadService);
    }
}

