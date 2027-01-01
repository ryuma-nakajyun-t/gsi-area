package jp.co.demo.gsi.weather.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import jp.co.demo.gsi.weather.model.WeatherDownloadForm;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WeatherDataDownloadServiceTest {

    @Mock
    private JmaObsdlClient jmaObsdlClient;

    @InjectMocks
    private WeatherDataDownloadService weatherDataDownloadService;

    /**
     * 指定処理を実行する。
     */
    @Test
    void splitsLongRangeAndKeepsEachCsvAsAnArchiveEntry() throws Exception {
        // 事前準備
        byte[] csv = "sample csv".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        when(jmaObsdlClient.downloadCsv(anyString(), any(), any(), anyList()))
                .thenReturn(csv, csv, csv, csv);

        WeatherDownloadForm form = new WeatherDownloadForm();
        form.setStartDate(LocalDate.of(1875, 6, 1));
        form.setEndDate(LocalDate.of(2026, 12, 11));

        WeatherDownload result = weatherDataDownloadService.download(form);

        
        // 検証
        assertEquals("application/zip", result.contentType());
        
        // 検証
        assertEquals(4, result.requestCount());
        
        // 検証
        assertTrue(result.fileName().endsWith(".zip"));
        
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(result.content()))) {
            List<String> names = new ArrayList<>();
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                names.add(entry.getName());
            }
            // 検証
            assertEquals(4, names.size());
            // 検証
            assertEquals("tokyo_weather_18750601_19150531.csv", names.get(0));
            
            // 検証
            assertEquals("tokyo_weather_19950601_20261211.csv", names.get(3));
        }
        
        // 検証
        verify(jmaObsdlClient, times(4))
                .downloadCsv(anyString(), any(), any(), anyList());
    }

    /**
     * 指定処理を実行する。
     */
    @Test
    void returnsCsvDirectlyForAShortRange() throws Exception {
        // 事前準備
        byte[] csv = "sample csv".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        when(jmaObsdlClient.downloadCsv(anyString(), any(), any(), anyList())).thenReturn(csv);

        WeatherDownloadForm form = new WeatherDownloadForm();
        form.setStartDate(LocalDate.of(2025, 1, 1));
        form.setEndDate(LocalDate.of(2025, 1, 31));

        WeatherDownload result = weatherDataDownloadService.download(form);

        
        // 検証
        assertEquals("text/csv", result.contentType());
        
        // 検証
        assertEquals(1, result.requestCount());
        
        // 検証
        assertEquals("sample csv", new String(result.content(), java.nio.charset.StandardCharsets.UTF_8));
    }

    /**
     * 対象データをダウンロードする。
     */
    @Test
    void downloadsForTheSelectedNationalStation() throws Exception {
        // 事前準備
        byte[] csv = "station csv".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        when(jmaObsdlClient.downloadCsv(anyString(), any(), any(), anyList())).thenReturn(csv);

        WeatherDownloadForm form = new WeatherDownloadForm();
        form.setStartDate(LocalDate.of(2025, 1, 1));
        form.setEndDate(LocalDate.of(2025, 1, 2));

        WeatherDownload result = weatherDataDownloadService.download(form, "a0024");

        // 検証
        assertEquals("jma_weather_a0024_20250101_20250102.csv", result.fileName());
        // 検証
        verify(jmaObsdlClient).downloadCsv(
                "a0024",
                LocalDate.of(2025, 1, 1),
                LocalDate.of(2025, 1, 2),
                form.getElementCodes());
    }
}

