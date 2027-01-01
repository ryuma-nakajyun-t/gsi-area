package jp.co.demo.gsi.weather.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import jp.co.demo.gsi.weather.model.WeatherDownloadPage;
import jp.co.demo.gsi.weather.model.WeatherDownloadRecord;
import jp.co.demo.gsi.weather.model.WeatherOperationsSummary;
import jp.co.demo.gsi.weather.service.WeatherCsvRepository;
import jp.co.demo.common.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@Import(SecurityConfig.class)
@WebMvcTest(WeatherOperationsController.class)
class WeatherOperationsControllerTest {

        @Autowired
        private MockMvc mockMvc;

        @MockitoBean
        private WeatherCsvRepository csvRepository;

        /**
         * 指定処理を実行する。
         */
        @Test
        void showsDatabaseStatusMetricsAndRecentDownloads() throws Exception {
                // 事前準備
                when(csvRepository.findOperationsSummary())
                                .thenReturn(new WeatherOperationsSummary(
                                                1,
                                                "東京",
                                                LocalDateTime.of(2025, 1, 3, 10, 30)));
                when(csvRepository.findPage("", null, null, 1, 20))
                                .thenReturn(new WeatherDownloadPage(List.of(sampleRecord()), 1, 20, 1, 1));

                // 実行
                mockMvc.perform(get("/weather/operations"))
                                // 検証
                                .andExpect(status().isOk())
                                // 検証
                                .andExpect(view().name("weather-operations"))
                                // 検証
                                .andExpect(content().string(org.hamcrest.Matchers.containsString("接続正常")))
                                // 検証
                                .andExpect(content().string(org.hamcrest.Matchers.containsString("登録ファイル数")))
                                // 検証
                                .andExpect(content().string(org.hamcrest.Matchers.containsString("2025/01/03 10:30")))
                                // 検証
                                .andExpect(content().string(org.hamcrest.Matchers.containsString("東京")))
                                // 検証
                                .andExpect(content().string(
                                                org.hamcrest.Matchers.containsString("/weather/downloads/detail?")));
        }

        /**
         * 指定処理を実行する。
         */
        @Test
        void preservesFiltersAndShowsPagination() throws Exception {
                // 事前準備
                LocalDate periodStart = LocalDate.of(2025, 1, 1);
                LocalDate periodEnd = LocalDate.of(2025, 1, 31);
                when(csvRepository.findOperationsSummary())
                                .thenReturn(new WeatherOperationsSummary(45, "東京", LocalDateTime.now()));
                when(csvRepository.findPage("東京", periodStart, periodEnd, 2, 20))
                                .thenReturn(new WeatherDownloadPage(List.of(sampleRecord()), 2, 20, 45, 3));

                mockMvc.perform(get("/weather/operations")
                                .param("stationQuery", "東京")
                                .param("periodStart", "2025-01-01")
                                .param("periodEnd", "2025-01-31")
                                .param("page", "2"))
                                // 検証
                                .andExpect(status().isOk())
                                // 検証
                                .andExpect(content().string(org.hamcrest.Matchers.containsString("2")))
                                // 検証
                                .andExpect(content().string(org.hamcrest.Matchers.containsString("page=3")))
                                // 検証
                                .andExpect(content().string(org.hamcrest.Matchers.containsString("stationQuery")));

                
                // 検証
                verify(csvRepository).findPage("東京", periodStart, periodEnd, 2, 20);
        }

        /**
         * 指定処理を実行する。
         */
        @Test
        void rejectsAnInvalidFilterPeriod() throws Exception {
                // 事前準備
                // 実行
                mockMvc.perform(get("/weather/operations")
                                .param("periodStart", "2025-02-01")
                                .param("periodEnd", "2025-01-01"))
                                // 検証
                                .andExpect(status().isBadRequest())
                                // 検証
                                .andExpect(view().name("weather-operations"))
                                // 検証
                                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                                                "開始日は終了日以前にしてください")));

                
                verifyNoInteractions(csvRepository);
        }

        /**
         * 指定処理を実行する。
         */
        @Test
        void showsUnavailableDatabaseConfiguration() throws Exception {
                // 事前準備
                when(csvRepository.findOperationsSummary())
                                .thenThrow(new IllegalStateException(
                                                "WEATHER_DB_URL と WEATHER_DB_USERNAME を設定してください"));

                // 実行
                mockMvc.perform(get("/weather/operations"))
                                // 検証
                                .andExpect(status().isServiceUnavailable())
                                // 検証
                                .andExpect(view().name("weather-operations"))
                                // 検証
                                .andExpect(content().string(org.hamcrest.Matchers.containsString("設定未完了")))
                                // 検証
                                .andExpect(content().string(org.hamcrest.Matchers.containsString("確認できず")))
                                // 検証
                                .andExpect(content().string(org.hamcrest.Matchers.containsString("WEATHER_DB_URL")));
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

