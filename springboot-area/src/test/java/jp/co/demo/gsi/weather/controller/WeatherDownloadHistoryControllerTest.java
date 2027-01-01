package jp.co.demo.gsi.weather.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import jp.co.demo.gsi.weather.model.WeatherDownloadRecord;
import jp.co.demo.gsi.weather.service.WeatherCsvRepository;
import jp.co.demo.gsi.weather.service.WeatherDownload;
import jp.co.demo.common.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@Import(SecurityConfig.class)
@WebMvcTest(WeatherDownloadHistoryController.class)
class WeatherDownloadHistoryControllerTest {

        @Autowired
        private MockMvc mockMvc;

        @MockitoBean
        private WeatherCsvRepository csvRepository;

        /**
         * 指定処理を実行する。
         */
        @Test
        void showsSavedDownloadsAndLinksToTheirDetails() throws Exception {
                // 事前準備
                when(csvRepository.findAll()).thenReturn(List.of(sampleRecord()));

                // 実行
                mockMvc.perform(get("/weather/downloads"))
                                // 検証
                                .andExpect(status().isOk())
                                // 検証
                                .andExpect(view().name("weather-downloads"))
                                // 検証
                                .andExpect(content().string(org.hamcrest.Matchers.containsString("東京")))
                                // 検証
                                .andExpect(content().string(org.hamcrest.Matchers.containsString("日平均気温")))
                                // 検証
                                .andExpect(content().string(
                                                org.hamcrest.Matchers.containsString("/weather/downloads/detail?")));
        }

        /**
         * 指定処理を実行する。
         */
        @Test
        void showsDownloadDetailsAndOffersTheSavedFile() throws Exception {
                // 事前準備
                when(csvRepository.findByKey(
                                "s47662",
                                LocalDate.of(2025, 1, 1),
                                LocalDate.of(2025, 1, 2),
                                "101,201"))
                                .thenReturn(Optional.of(sampleRecord()));

                // 実行
                mockMvc.perform(get("/weather/downloads/detail")
                                .param("stationCode", "s47662")
                                .param("startDate", "2025-01-01")
                                .param("endDate", "2025-01-02")
                                .param("elementCodes", "101,201"))
                                // 検証
                                .andExpect(status().isOk())
                                // 検証
                                .andExpect(view().name("weather-download-detail"))
                                // 検証
                                .andExpect(content().string(org.hamcrest.Matchers.containsString("東京（s47662）")))
                                // 検証
                                .andExpect(content().string(
                                                org.hamcrest.Matchers
                                                                .containsString("tokyo_weather_20250101_20250102.csv")))
                                // 検証
                                .andExpect(content().string(
                                                org.hamcrest.Matchers.containsString("/weather/downloads/file?")));
        }

        /**
         * 指定処理を実行する。
         */
        @Test
        void returnsNotFoundForAnUnknownDownload() throws Exception {
                // 事前準備
                when(csvRepository.findByKey(
                                "s47662",
                                LocalDate.of(2025, 1, 1),
                                LocalDate.of(2025, 1, 2),
                                "101,201"))
                                .thenReturn(Optional.empty());

                // 実行
                mockMvc.perform(get("/weather/downloads/detail")
                                .param("stationCode", "s47662")
                                .param("startDate", "2025-01-01")
                                .param("endDate", "2025-01-02")
                                .param("elementCodes", "101,201"))
                                // 検証
                                .andExpect(status().isNotFound())
                                // 検証
                                .andExpect(view().name("weather-download-detail"))
                                // 検証
                                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                                                "指定された登録データが見つかりません")));
        }

        /**
         * 対象データをダウンロードする。
         */
        @Test
        void downloadsTheStoredFile() throws Exception {
                // 事前準備
                byte[] csv = "date,temp\n2025-01-01,10.0".getBytes(java.nio.charset.StandardCharsets.UTF_8);
                when(csvRepository.findFile(
                                "s47662",
                                LocalDate.of(2025, 1, 1),
                                LocalDate.of(2025, 1, 2),
                                "101,201"))
                                .thenReturn(Optional.of(new WeatherDownload(
                                                "tokyo_weather_20250101_20250102.csv",
                                                "text/csv",
                                                csv,
                                                0)));

                mockMvc.perform(get("/weather/downloads/file")
                                .param("stationCode", "s47662")
                                .param("startDate", "2025-01-01")
                                .param("endDate", "2025-01-02")
                                .param("elementCodes", "101,201"))
                                // 検証
                                .andExpect(status().isOk())
                                // 検証
                                .andExpect(content().contentType(MediaType.parseMediaType("text/csv")))
                                // 検証
                                .andExpect(header().string(
                                                "Content-Disposition",
                                                org.hamcrest.Matchers
                                                                .containsString("tokyo_weather_20250101_20250102.csv")))
                                // 検証
                                .andExpect(content().bytes(csv));

                // 検証
                verify(csvRepository).findFile(
                                "s47662",
                                LocalDate.of(2025, 1, 1),
                                LocalDate.of(2025, 1, 2),
                                "101,201");
        }

        /**
         * 指定処理を実行する。
         */
        @Test
        void explainsWhenDatabaseConfigurationIsMissing() throws Exception {
                // 事前準備
                when(csvRepository.findAll())
                                .thenThrow(new IllegalStateException("WEATHER_DB_URL と WEATHER_DB_USERNAME を設定してください"));

                // 実行
                mockMvc.perform(get("/weather/downloads"))
                                // 検証
                                .andExpect(status().isServiceUnavailable())
                                // 検証
                                .andExpect(view().name("weather-downloads"))
                                // 検証
                                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                                                "WEATHER_DB_URL と WEATHER_DB_USERNAME")));
        }

        
        /**
         * テスト用データを生成する。
         */
        private WeatherDownloadRecord sampleRecord() {
                return new WeatherDownloadRecord(
                                "s47662",
                                "東京",
                                "44",
                                LocalDate.of(2025, 1, 1),
                                LocalDate.of(2025, 1, 2),
                                "101,201",
                                "tokyo_weather_20250101_20250102.csv",
                                "text/csv",
                                LocalDateTime.of(2025, 1, 3, 10, 30),
                                2048);
        }
}

