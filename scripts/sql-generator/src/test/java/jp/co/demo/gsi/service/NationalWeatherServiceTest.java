package jp.co.demo.gsi.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import jp.co.demo.gsi.model.WeatherDownloadForm;
import org.junit.jupiter.api.Test;

class NationalWeatherServiceTest {

    @Test
    void requiresDatabaseConfigurationBeforeFetchingJmaData() {
        // 事前準備
        // 実行
        JmaStationCatalogClient stationCatalogClient = mock(JmaStationCatalogClient.class);
        WeatherDataDownloadService downloadService = mock(WeatherDataDownloadService.class);
        WeatherCsvRepository csvRepository = new WeatherCsvRepository("", "", "");
        NationalWeatherService service =
                new NationalWeatherService(stationCatalogClient, downloadService, csvRepository);

        // 検証
        assertThrows(
                IllegalStateException.class,
                () -> service.importToDatabase(
                        new WeatherDownloadForm(),
                        "11",
                        "a0024"));
        verifyNoInteractions(stationCatalogClient, downloadService);
    }
}

